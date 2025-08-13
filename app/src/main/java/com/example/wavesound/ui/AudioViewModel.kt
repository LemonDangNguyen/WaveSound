package com.example.wavesound.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.wavesound.data.audio.AudioRepository
import com.example.wavesound.domain.model.SplitSpectrum
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AudioViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = AudioRepository(app.applicationContext)

    val splitSpectrum: StateFlow<SplitSpectrum> =
        repo.spectrum.filterNotNull()
            .stateIn(viewModelScope, SharingStarted.Lazily,
                SplitSpectrum(FloatArray(128), FloatArray(128))
            )

    fun start() {
        repo.start()
    }

    fun stop() {
        viewModelScope.launch { repo.stop() }
    }
}
