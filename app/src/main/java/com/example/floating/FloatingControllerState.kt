package com.example.floating

import com.example.domain.model.TranslationSessionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class FloatingUiState(
    val isServiceRunning: Boolean = false,
    val isBubbleVisible: Boolean = true,
    val isBubbleMinimized: Boolean = false,
    val isMenuExpanded: Boolean = false,
    val isAutoTranslateActive: Boolean = false,
    val isScanningPaused: Boolean = false,
    val isAreaSelectorVisible: Boolean = false,
    val isCapturingOrTranslating: Boolean = false,
    val showOriginalOverlay: Boolean = false,
    val showTranslationOverlay: Boolean = true,
    val selectedBlockIndex: Int = 0,
    val currentResult: TranslationSessionResult? = null,
    val statusBanner: String? = null,
    val errorMessage: String? = null
) {
    val activeBlock get() = currentResult?.blocks?.getOrNull(selectedBlockIndex)
}

class FloatingControllerState {
    private val _uiState = MutableStateFlow(FloatingUiState())
    val uiState: StateFlow<FloatingUiState> = _uiState.asStateFlow()

    fun update(transform: (FloatingUiState) -> FloatingUiState) {
        _uiState.update(transform)
    }

    fun selectNextBlock() {
        _uiState.update { state ->
            val count = state.currentResult?.blocks?.size ?: 0
            if (count == 0) state else state.copy(selectedBlockIndex = (state.selectedBlockIndex + 1) % count)
        }
    }

    fun selectPreviousBlock() {
        _uiState.update { state ->
            val count = state.currentResult?.blocks?.size ?: 0
            if (count == 0) state else {
                val prev = if (state.selectedBlockIndex <= 0) count - 1 else state.selectedBlockIndex - 1
                state.copy(selectedBlockIndex = prev)
            }
        }
    }

    fun clearStatusAndError() {
        _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
    }
}
