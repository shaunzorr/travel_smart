package dev.waypoint.feature.scan

import androidx.lifecycle.ViewModel
import dev.waypoint.core.bcbp.BcbpParser
import dev.waypoint.core.bcbp.BcbpResult
import dev.waypoint.core.bcbp.BoardingPass
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ScanUiState(
    val pass: BoardingPass? = null,
    val message: String? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor() : ViewModel() {
    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    /** Camera frames call this many times a second; the first good pass wins. */
    fun onRawValues(values: List<String>) {
        if (_state.value.pass != null) return
        val pass = values.firstNotNullOfOrNull { (BcbpParser.parse(it) as? BcbpResult.Success)?.pass }
        if (pass != null) {
            _state.update { it.copy(pass = pass, message = null) }
        } else if (values.isNotEmpty()) {
            val reason = values.firstNotNullOfOrNull { (BcbpParser.parse(it) as? BcbpResult.Failure)?.reason }
            _state.update { it.copy(message = "Found a barcode, but it isn't a boarding pass" + (reason?.let { r -> " ($r)" } ?: "")) }
        }
    }

    fun onImageResult(values: List<String>?) {
        when {
            values == null -> _state.update { it.copy(message = "Couldn't read that image") }
            values.isEmpty() -> _state.update { it.copy(message = "No barcode found in that image. Crop closer to the barcode and try again.") }
            else -> onRawValues(values)
        }
    }

    fun reset() = _state.update { ScanUiState() }
}
