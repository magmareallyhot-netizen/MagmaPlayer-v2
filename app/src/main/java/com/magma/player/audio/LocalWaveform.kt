package com.magma.player.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

internal object LocalWaveform {
    const val BAR_COUNT = 52
    private val cache = LruCache<String, FloatArray>(12)
    private val readLock = Mutex()

    suspend fun read(context: Context, uri: Uri, revision: Long): FloatArray? = readLock.withLock {
        val key = "${uri}#${revision}"
        cache.get(key)?.let { return@withLock it }
        if (uri.scheme != "content" && uri.scheme != "file") return@withLock null
        withContext(Dispatchers.IO) {
            val thread = Process.myTid()
            val oldPriority = Process.getThreadPriority(thread)
            try {
                Process.setThreadPriority(thread, Process.THREAD_PRIORITY_BACKGROUND)
                sample(context, uri)?.also { cache.put(key, it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                Process.setThreadPriority(thread, oldPriority)
            }
        }
    }

    private suspend fun sample(context: Context, uri: Uri): FloatArray? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val duration = format.getLong(MediaFormat.KEY_DURATION).takeIf { it > 0 } ?: return null
            extractor.selectTrack(index)
            if (mime == "audio/raw") return samplePcm(extractor, format, duration)
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val bins = FloatArray(BAR_COUNT)
                val details = MediaCodec.BufferInfo()
                var encoding = AudioFormat.ENCODING_PCM_16BIT
                val deadline = SystemClock.elapsedRealtime() + 6500
                for (i in bins.indices) {
                    currentCoroutineContext().ensureActive()
                    if (SystemClock.elapsedRealtime() >= deadline) return null
                    extractor.seekTo(((i + .45) * duration / BAR_COUNT).toLong(),
                        MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    if (i > 0) codec.flush()
                    var inputEnded = false
                    var decodedBuffers = 0
                    val regionDeadline = SystemClock.elapsedRealtime() + 100
                    while (decodedBuffers < 2 && SystemClock.elapsedRealtime() < regionDeadline) {
                        currentCoroutineContext().ensureActive()
                        if (!inputEnded) {
                            val inputIndex = codec.dequeueInputBuffer(1_000)
                            if (inputIndex >= 0) {
                                val input = codec.getInputBuffer(inputIndex) ?: return null
                                val bytes = extractor.readSampleData(input, 0)
                                if (bytes < 0) {
                                    codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputEnded = true
                                } else {
                                    codec.queueInputBuffer(inputIndex, 0, bytes, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outputIndex = codec.dequeueOutputBuffer(details, 1_000)
                        if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val pcm = codec.outputFormat
                            if (pcm.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = pcm.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else if (outputIndex >= 0) {
                            val output = codec.getOutputBuffer(outputIndex)
                            if (output != null && details.size > 0) {
                                bins[i] = maxOf(bins[i], peak(output, details.offset, details.size, encoding))
                                decodedBuffers++
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                            if (details.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                    if (decodedBuffers == 0) return null
                }
                return normalize(bins)
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private suspend fun samplePcm(extractor: MediaExtractor, format: MediaFormat, duration: Long): FloatArray? {
        val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        val capacity = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(65_536, 1_048_576)
        } else {
            65_536
        }
        val buffer = ByteBuffer.allocateDirect(capacity)
        val bins = FloatArray(BAR_COUNT)
        for (i in bins.indices) {
            currentCoroutineContext().ensureActive()
            extractor.seekTo(((i + .45) * duration / BAR_COUNT).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            buffer.clear()
            val length = extractor.readSampleData(buffer, 0)
            if (length <= 0) return null
            bins[i] = peak(buffer, 0, length, encoding)
        }
        return normalize(bins)
    }

    private fun normalize(bins: FloatArray): FloatArray {
        val maximum = (bins.maxOrNull() ?: 0f).coerceAtLeast(.02f)
        return FloatArray(bins.size) { (.11f + .89f * sqrt(bins[it] / maximum)).coerceIn(.11f, 1f) }
    }

    private fun peak(buffer: ByteBuffer, offset: Int, size: Int, encoding: Int): Float {
        buffer.order(ByteOrder.nativeOrder())
        val width = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_8BIT -> 1
            else -> 2
        }
        var largest = 0f
        var position = offset
        while (position + width <= offset + size) {
            val amplitude = when (encoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> buffer.getFloat(position)
                AudioFormat.ENCODING_PCM_32BIT -> buffer.getInt(position) / 2147483648f
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                    val low = buffer.get(position).toInt() and 255
                    val middle = buffer.get(position + 1).toInt() and 255
                    val high = buffer.get(position + 2).toInt()
                    ((high shl 16) or (middle shl 8) or low) / 8388608f
                }
                AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get(position).toInt() and 255) - 128) / 128f
                else -> buffer.getShort(position) / 32768f
            }
            if (amplitude.isFinite()) largest = maxOf(largest, abs(amplitude))
            position += width * 5
        }
        return largest
    }
}
