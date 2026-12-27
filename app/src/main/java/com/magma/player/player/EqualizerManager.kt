package com.magma.player.player

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.magma.player.R
import com.magma.player.data.model.EqualizerState
import dagger.hilt.android.qualifiers.ApplicationContext
import com.magma.player.data.repository.PrefsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional multi-band equalizer + bass boost.
 *
 * Design goal: **zero processing by default**. No [Equalizer] or [BassBoost]
 * object is created until the user explicitly turns the feature on, so the
 * original PCM reaches the output untouched. Turning it off releases the
 * native engines instead of merely bypassing them.
 *
 * The real band count is queried from the device (it is 10 on most phones,
 * 5 on some others) — the UI renders whatever the hardware reports.
 */
@Singleton
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class EqualizerManager @Inject constructor(
    private val player: ExoPlayer,
    private val prefs: PrefsStore,
    @ApplicationContext context: Context,
) {

    private val references by lazy {
        context.resources.openRawResource(R.raw.vlc_eq_curves).bufferedReader().useLines { ReferenceEqPreset.parse(it) }
    }

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var sessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var bassSupported: Boolean? = null

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    init {
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachToSession(audioSessionId)
            }
        })
        val current = player.audioSessionId
        if (current != C.AUDIO_SESSION_ID_UNSET) attachToSession(current)
    }

    /* ------------------------------------------------------------------ */
    /* Session handling                                                    */
    /* ------------------------------------------------------------------ */

    private fun attachToSession(id: Int) {
        if (id == sessionId) return
        releaseEffects()
        sessionId = id
        if (id != C.AUDIO_SESSION_ID_UNSET) {
            probeBassBoost()
            if (prefs.eqEnabled) createEffects()
        }
        publishState()
    }

    /** Cheap capability probe: create + release with effects disabled. */
    private fun probeBassBoost() {
        if (bassSupported != null || sessionId == C.AUDIO_SESSION_ID_UNSET) return
        bassSupported = runCatching {
            val probe = BassBoost(PRIORITY, sessionId)
            probe.enabled = false
            probe.release()
            true
        }.getOrDefault(false)
    }

    private fun createEffects() {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return

        if (equalizer == null) {
            equalizer = runCatching {
                Equalizer(PRIORITY, sessionId).apply { enabled = prefs.eqEnabled }
            }.getOrNull()
        }

        if (bassBoost == null && bassSupported != false) {
            bassBoost = runCatching {
                BassBoost(PRIORITY, sessionId).apply {
                    enabled = prefs.bassBoostEnabled
                    if (hasControl() && prefs.bassBoostEnabled) {
                        setStrength(
                            (prefs.bassBoostStrength * 1000)
                                .toInt().coerceIn(0, 1000).toShort()
                        )
                    }
                }
            }.getOrNull()
            if (bassBoost != null) bassSupported = true
        }

        applyStoredBandLevels()
    }

    private fun releaseEffects() {
        equalizer?.let { eq ->
            runCatching { eq.enabled = false }
            runCatching { eq.release() }
        }
        equalizer = null
        bassBoost?.let { bass ->
            runCatching { bass.enabled = false }
            runCatching { bass.release() }
        }
        bassBoost = null
    }

    /* ------------------------------------------------------------------ */
    /* Public API                                                          */
    /* ------------------------------------------------------------------ */

    fun setEnabled(enabled: Boolean) {
        prefs.eqEnabled = enabled
        if (enabled) {
            createEffects()
            equalizer?.let { runCatching { it.enabled = true } }
        } else {
            // Full release = the audio chain is guaranteed to be untouched.
            releaseEffects()
        }
        publishState()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        runCatching { eq.setBandLevel(bandIndex.toShort(), levelMb.toShort()) }
        val stored = currentBandLevels().toMutableList()
        if (bandIndex in stored.indices) {
            stored[bandIndex] = levelMb
            prefs.eqBandLevels = stored
        }
        prefs.eqPresetName = CUSTOM_PRESET
        publishState()
    }

    fun selectPreset(name: String) {
        val eq = equalizer ?: return
        val reference = references.firstOrNull { it.id == name }
        val applied = if (reference != null) {
            applyReference(eq, reference)
        } else {
            val count = eq.numberOfPresets.toInt()
            val index = (0 until count).firstOrNull { eq.getPresetName(it.toShort()) == name } ?: return
            runCatching { eq.usePreset(index.toShort()) }.isSuccess
        }
        if (!applied) {
            publishState()
            return
        }
        prefs.eqPresetName = name
        prefs.eqBandLevels = currentBandLevels()
        publishState()
    }

    fun setBassBoost(enabled: Boolean, strength: Float) {
        prefs.bassBoostEnabled = enabled
        prefs.bassBoostStrength = strength.coerceIn(0f, 1f)

        if (bassBoost == null && enabled) createEffects()
        bassBoost?.let { bass ->
            runCatching {
                bass.enabled = enabled
                if (enabled && bass.hasControl()) {
                    bass.setStrength((strength * 1000).toInt().coerceIn(0, 1000).toShort())
                }
            }
        }
        publishState()
    }

    /** Turns off every effect and releases the native engines. */
    fun disableAllProcessing() {
        prefs.eqEnabled = false
        prefs.bassBoostEnabled = false
        prefs.bassBoostStrength = 0f
        releaseEffects()
        publishState()
    }

    fun resetToFlat() {
        val eq = equalizer ?: return
        val count = eq.numberOfBands.toInt()
        val flat = 0.coerceIn(eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
        repeat(count) { runCatching { eq.setBandLevel(it.toShort(), flat.toShort()) } }
        prefs.eqBandLevels = List(count) { flat }
        prefs.eqPresetName = CUSTOM_PRESET
        publishState()
    }

    /* ------------------------------------------------------------------ */

    private fun currentBandLevels(): List<Int> {
        val eq = equalizer ?: return prefs.eqBandLevels
        val count = eq.numberOfBands.toInt()
        return (0 until count).map { band ->
            runCatching { eq.getBandLevel(band.toShort()).toInt() }
                .getOrDefault(prefs.eqBandLevels.getOrNull(band) ?: 0)
        }
    }

    private fun applyReference(eq: Equalizer, preset: ReferenceEqPreset): Boolean {
        return runCatching {
            val centers = List(eq.numberOfBands.toInt()) { eq.getCenterFreq(it.toShort()) / 1000 }
            val range = eq.bandLevelRange
            val target = preset.levels(centers, range[0].toInt(), range[1].toInt())
            val before = currentBandLevels()
            try {
                target.forEachIndexed { band, gain -> eq.setBandLevel(band.toShort(), gain.toShort()) }
            } catch (failure: RuntimeException) {
                before.forEachIndexed { band, gain -> runCatching { eq.setBandLevel(band.toShort(), gain.toShort()) } }
                throw failure
            }
        }.isSuccess
    }

    private fun applyStoredBandLevels() {
        val eq = equalizer ?: return
        val reference = references.firstOrNull { it.id == prefs.eqPresetName }
        if (reference != null && applyReference(eq, reference)) return
        val stored = prefs.eqBandLevels
        val count = eq.numberOfBands.toInt()
        (0 until count).forEach { band ->
            val level = stored.getOrNull(band) ?: return@forEach
            runCatching { eq.setBandLevel(band.toShort(), level.toShort()) }
        }
    }

    private fun publishState() {
        val eq = equalizer
        val bass = bassBoost
        val bandCount = eq?.numberOfBands?.toInt() ?: 0
        val range = eq?.bandLevelRange

        _state.value = EqualizerState(
            available = eq != null,
            enabled = prefs.eqEnabled && eq != null,
            bandCount = bandCount,
            bandMinMb = range?.get(0)?.toInt() ?: 0,
            bandMaxMb = range?.get(1)?.toInt() ?: 0,
            bandFrequenciesHz = eq?.let { e ->
                (0 until bandCount).map { e.getCenterFreq(it.toShort()) / 1000 }
            } ?: emptyList(),
            bandLevelsMb = if (eq != null) currentBandLevels() else emptyList(),
            presetNames = eq?.let { e ->
                (0 until e.numberOfPresets.toInt()).map { e.getPresetName(it.toShort()) }
            } ?: emptyList(),
            referencePresets = if (eq == null) emptyList() else references.map { it.id to it.label },
            presetName = prefs.eqPresetName,
            bassBoostAvailable = bassSupported ?: (sessionId != C.AUDIO_SESSION_ID_UNSET),
            bassBoostEnabled = prefs.bassBoostEnabled && bass?.enabled == true,
            bassBoostStrength = prefs.bassBoostStrength,
            sessionId = sessionId,
        )
    }

    companion object {
        private const val PRIORITY = 1000
        const val CUSTOM_PRESET = "Personale"
    }
}
