package com.magma.player.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.util.LruCache
import android.util.Log
import com.magma.player.data.model.Track
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext

internal object LocalBeatAnalysis {
    private const val TARGET_RATE = 2400
    private val cache = object : LruCache<String, BeatEnvelope>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: BeatEnvelope): Int = value.size
    }

    fun read(context: Context, track: Track) = channelFlow {
        val uri = Uri.parse(track.uri)
        if (uri.scheme != "content" && uri.scheme != "file") return@channelFlow
        val key = "${track.uri}|${track.sizeBytes}|${track.dateModified}"
        cache.get(key)?.let {
            trySend(it)
            return@channelFlow
        }
        withContext(Dispatchers.IO) {
            val thread = Process.myTid()
            val oldPriority = Process.getThreadPriority(thread)
            try {
                Process.setThreadPriority(thread, Process.THREAD_PRIORITY_BACKGROUND)
                decode(context, uri, track.durationMs, onPartial = { trySend(it) })?.let {
                    cache.put(key, it)
                    if (Log.isLoggable("MagmaBeat", Log.DEBUG)) Log.d("MagmaBeat", "Analyzed ${it.size} PCM windows")
                    trySend(it)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed analysis leaves normal playback and seeking available.
            } finally {
                Process.setThreadPriority(thread, oldPriority)
            }
        }
    }.buffer(Channel.CONFLATED)

    private suspend fun decode(
        context: Context, uri: Uri, durationMs: Long, onPartial: (BeatEnvelope) -> Unit,
    ): BeatEnvelope? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(index)
            val fileDuration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
            val decoder = PcmReader(BeatAccumulator(maxOf(durationMs, fileDuration)),
                extractor.sampleTime.coerceAtLeast(0L), onPartial)
            decoder.format(format)
            val cancellation = currentCoroutineContext()
            if (mime == "audio/raw") {
                val capacity = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                    format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(65_536, 2_097_152) else 65_536
                val raw = ByteBuffer.allocateDirect(capacity)
                while (true) {
                    cancellation.ensureActive()
                    raw.clear()
                    val time = extractor.sampleTime
                    val length = extractor.readSampleData(raw, 0)
                    if (length <= 0 || time < 0) break
                    decoder.consume(raw, 0, length, time)
                    if (!extractor.advance()) break
                }
                return decoder.finish()
            }

            // Keep analysis off the playback decoder and leave the audio sink untouched.
            val software = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull {
                !it.isEncoder && it.isSoftwareOnly && it.supportedTypes.any { type -> type.equals(mime, true) }
            } ?: return null
            val codec = MediaCodec.createByCodecName(software.name)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                var inputEnded = false
                var lastOutputAt = SystemClock.elapsedRealtime()
                val details = MediaCodec.BufferInfo()
                while (true) {
                    cancellation.ensureActive()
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
                    val output = codec.dequeueOutputBuffer(details, 2_000)
                    if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) decoder.format(codec.outputFormat)
                    if (output >= 0) {
                        val pcm = codec.getOutputBuffer(output)
                        if (pcm != null && details.size > 0) {
                            decoder.consume(pcm, details.offset, details.size, details.presentationTimeUs)
                            lastOutputAt = SystemClock.elapsedRealtime()
                        }
                        codec.releaseOutputBuffer(output, false)
                        if (details.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return decoder.finish()
                    }
                    if (SystemClock.elapsedRealtime() - lastOutputAt >= 1800) return null
                }
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private class PcmReader(
        private val accumulator: BeatAccumulator,
        private val originUs: Long,
        private val publish: (BeatEnvelope) -> Unit,
    ) {
        private var channels = 1
        private var rate = 44_100
        private var encoding = AudioFormat.ENCODING_PCM_16BIT
        private var stride = 18
        private var width = 2
        private var nextPublishUs = 550_000L

        fun format(format: MediaFormat) {
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 32)
            rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(1, 768_000)
            encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
            width = when (encoding) {
                AudioFormat.ENCODING_PCM_8BIT -> 1
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
                else -> 2
            }
            stride = (rate / TARGET_RATE).coerceAtLeast(1)
            accumulator.sampleRate(rate / stride)
        }

        fun consume(buffer: ByteBuffer, offset: Int, bytes: Int, ptsUs: Long) {
            buffer.order(ByteOrder.nativeOrder())
            val base = ptsUs - originUs
            val frameBytes = width * channels
            val frames = minOf(bytes, buffer.limit() - offset) / frameBytes
            var frame = 0
            while (frame < frames) {
                val samples = minOf(stride, frames - frame)
                var mono = 0f
                // Bounded box filter over the block, before decimating.
                for (within in 0 until samples) {
                    val cursor = offset + (frame + within) * frameBytes
                    for (channel in 0 until channels) {
                        val value = sample(buffer, cursor + channel * width)
                        if (value.isFinite()) mono += value.coerceIn(-1f, 1f)
                    }
                }
                val time = base + frame * 1_000_000L / rate
                accumulator.sample(time, mono / (samples * channels))
                frame += samples
            }
            val end = base + frames * 1_000_000L / rate
            if (end >= nextPublishUs) {
                publish(accumulator.snapshot(complete = false))
                nextPublishUs = end + if (end < 8_000_000L) 2_500_000L else 12_000_000L
            }
        }

        fun finish() = accumulator.snapshot(complete = true).takeIf { it.size > 0 }

        private fun sample(buffer: ByteBuffer, offset: Int): Float = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> buffer.getFloat(offset)
            AudioFormat.ENCODING_PCM_32BIT -> buffer.getInt(offset) / 2147483648f
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                val lo = buffer.get(offset).toInt() and 255
                val mid = buffer.get(offset + 1).toInt() and 255
                ((buffer.get(offset + 2).toInt() shl 16) or (mid shl 8) or lo) / 8388608f
            }
            AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get(offset).toInt() and 255) - 128) / 128f
            else -> buffer.getShort(offset) / 32768f
        }
    }
}

