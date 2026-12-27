package com.magma.player.ui.screens

import androidx.lifecycle.ViewModel
import com.magma.player.data.model.EqualizerState
import com.magma.player.player.EqualizerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val manager: EqualizerManager,
) : ViewModel() {

    val state: StateFlow<EqualizerState> = manager.state

    fun setEnabled(enabled: Boolean) = manager.setEnabled(enabled)

    fun setBandLevel(bandIndex: Int, levelMb: Int) = manager.setBandLevel(bandIndex, levelMb)

    fun selectPreset(name: String) = manager.selectPreset(name)

    fun setBassBoost(enabled: Boolean, strength: Float) =
        manager.setBassBoost(enabled, strength)

    fun disableAllProcessing() = manager.disableAllProcessing()

    fun resetToFlat() = manager.resetToFlat()
}
