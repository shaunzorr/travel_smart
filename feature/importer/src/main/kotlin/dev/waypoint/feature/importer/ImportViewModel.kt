package dev.waypoint.feature.importer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.data.importer.ImportDraft
import dev.waypoint.core.data.importer.ImportOutcome
import dev.waypoint.core.data.importer.ImportRepository
import dev.waypoint.core.data.importer.ImportSelection
import dev.waypoint.core.data.importer.ImportTarget
import dev.waypoint.core.data.importer.ReadResult
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TripOption(val id: Long, val name: String)

/** The user's choices on the review screen. Everything starts ticked. */
data class Review(
    val draft: ImportDraft,
    val flights: Set<Int>,
    val stays: Set<Int>,
    val plans: Set<Int>,
    val keepDocument: Boolean,
    /** null = new trip named [newTripName]. */
    val tripId: Long?,
    val newTripName: String,
    val trips: List<TripOption>,
) {
    val count: Int get() = flights.size + stays.size + plans.size + if (keepDocument) 1 else 0
    val canSave: Boolean get() = count > 0 && (tripId != null || newTripName.isNotBlank())
}

sealed interface ImportUiState {
    data object Reading : ImportUiState
    data class Reviewing(val review: Review, val saving: Boolean = false) : ImportUiState
    data class Failed(val message: String, val needsKey: Boolean) : ImportUiState
    data class Done(val outcome: ImportOutcome) : ImportUiState
}

@HiltViewModel
class ImportViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val importer: ImportRepository,
    private val trips: TripRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val dest = savedState.toRoute<ImportDestination>()
    private val _state = MutableStateFlow<ImportUiState>(ImportUiState.Reading)
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    init { read() }

    fun read() {
        _state.value = ImportUiState.Reading
        viewModelScope.launch {
            _state.value = when (val r = importer.read(dest.uris.map(Uri::parse), dest.text)) {
                is ReadResult.Failed -> ImportUiState.Failed(r.message, r.needsKey)
                is ReadResult.Ready -> {
                    val d = r.draft
                    val options = trips.observeTrips().first().map { TripOption(it.trip.id, it.trip.name) }
                    ImportUiState.Reviewing(
                        Review(
                            draft = d,
                            flights = d.flights.indices.toSet(), stays = d.stays.indices.toSet(), plans = d.plans.indices.toSet(),
                            keepDocument = d.files.isNotEmpty() || d.document != null,
                            tripId = d.suggestedTripId, newTripName = d.tripName, trips = options,
                        ),
                    )
                }
            }
        }
    }

    /** True once a key is saved, so the error screen can retry without leaving. */
    suspend fun hasKey(): Boolean = settings.claudeKey() != null

    fun edit(change: (Review) -> Review) = _state.update { s -> if (s is ImportUiState.Reviewing && !s.saving) s.copy(review = change(s.review)) else s }

    fun save() {
        val s = _state.value as? ImportUiState.Reviewing ?: return
        val r = s.review
        if (!r.canSave) return
        _state.value = s.copy(saving = true)
        viewModelScope.launch {
            val outcome = importer.apply(
                r.draft,
                ImportSelection(r.flights, r.stays, r.plans, r.keepDocument, r.tripId?.let { ImportTarget.ExistingTrip(it) } ?: ImportTarget.NewTrip(r.newTripName.trim())),
            )
            _state.value = ImportUiState.Done(outcome)
        }
    }
}
