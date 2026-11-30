package dev.waypoint.feature.trips.document

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.FlightRepository
import dev.waypoint.core.data.repository.TripContentRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.model.DocumentKind
import dev.waypoint.core.model.StoredFile
import dev.waypoint.core.model.TravelDocument
import dev.waypoint.feature.trips.DocumentEditDestination
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a document can belong to. Exactly one of the ids is set besides [tripId]. */
data class AttachTarget(val label: String, val tripId: Long?, val flightId: Long? = null, val stayId: Long? = null, val planId: Long? = null)

data class DocumentForm(
    val kind: DocumentKind = DocumentKind.BOOKING,
    val title: String = "",
    val reference: String = "",
    val phone: String = "",
    val expiresOn: LocalDate? = null,
    val notes: String = "",
    val file: StoredFile? = null,
    val target: AttachTarget? = null,
) {
    val canSave: Boolean get() = title.isNotBlank() && target != null && (file != null || reference.isNotBlank() || notes.isNotBlank() || phone.isNotBlank())
}

data class DocumentEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val form: DocumentForm = DocumentForm(),
    val targets: List<AttachTarget> = emptyList(),
    val importing: Boolean = false,
    val message: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class DocumentEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val trips: TripRepository,
    private val flights: FlightRepository,
    private val content: TripContentRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val dest = savedState.toRoute<DocumentEditDestination>()
    private var existing: TravelDocument? = null
    private val _state = MutableStateFlow(DocumentEditUiState())
    val state: StateFlow<DocumentEditUiState> = _state.asStateFlow()
    private var pendingPhoto: File? = null

    init {
        viewModelScope.launch {
            val doc = dest.documentId.takeIf { it != 0L }?.let { content.document(it) }
            existing = doc
            val flightId = doc?.flightId ?: dest.flightId.takeIf { it != 0L }
            val tripId = doc?.tripId ?: dest.tripId.takeIf { it != 0L }
                ?: flightId?.let { id -> flights.observeFlights().first().firstOrNull { it.flight.id == id }?.flight?.tripId }
            val targets = targets(tripId, flightId)
            val wanted = when {
                doc != null -> targets.firstOrNull { it.flightId == doc.flightId && it.stayId == doc.stayId && it.planId == doc.planId }
                dest.flightId != 0L -> targets.firstOrNull { it.flightId == dest.flightId }
                dest.stayId != 0L -> targets.firstOrNull { it.stayId == dest.stayId }
                dest.planId != 0L -> targets.firstOrNull { it.planId == dest.planId }
                else -> null
            } ?: targets.firstOrNull()
            val form = doc?.let {
                DocumentForm(it.kind, it.title, it.reference.orEmpty(), it.phone.orEmpty(), it.expiresOn, it.notes.orEmpty(), it.file, wanted)
            } ?: DocumentForm(kind = if (dest.flightId != 0L) DocumentKind.BOARDING_PASS else DocumentKind.BOOKING, target = wanted)
            _state.value = DocumentEditUiState(loading = false, isNew = doc == null, form = form, targets = targets)
        }
    }

    /** The whole trip plus each of its flights, stays and plans; or just the flight when it has no trip. */
    private suspend fun targets(tripId: Long?, flightId: Long?): List<AttachTarget> {
        val overview = tripId?.let { trips.observeOverview(it).first() }
        if (overview == null) {
            val f = flightId?.let { id -> flights.observeFlights().first().firstOrNull { it.flight.id == id }?.flight } ?: return emptyList()
            return listOf(AttachTarget("Flight ${f.label} ${f.origin.code} → ${f.destination.code}", null, flightId = f.id))
        }
        val t = overview.trip
        return listOf(AttachTarget("Whole trip (${t.trip.name})", t.trip.id)) +
            t.legs.map { AttachTarget("Flight ${it.flight.label} ${it.flight.origin.code} → ${it.flight.destination.code}", t.trip.id, flightId = it.flight.id) } +
            t.stays.sortedBy { it.checkIn }.map { AttachTarget("Stay: ${it.name}", t.trip.id, stayId = it.id) } +
            t.plans.sortedBy { it.startAt }.map { AttachTarget("${it.kind.label}: ${it.title}", t.trip.id, planId = it.id) }
    }

    fun edit(change: (DocumentForm) -> DocumentForm) = _state.update { it.copy(form = change(it.form)) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun importFile(uri: Uri) {
        _state.update { it.copy(importing = true) }
        viewModelScope.launch {
            content.importFile(uri)
                .onSuccess { f -> _state.update { s -> s.copy(importing = false, form = s.form.copy(file = f, title = s.form.title.ifBlank { f.displayName.substringBeforeLast('.') })) } }
                .onFailure { e -> _state.update { it.copy(importing = false, message = e.message ?: "Couldn't add that file") } }
        }
    }

    /** A private file for the camera to fill; see [photoTaken]. */
    fun photoTarget(): File = content.newPhotoTarget().also { pendingPhoto = it }

    fun photoTaken(ok: Boolean) {
        val f = pendingPhoto ?: return
        pendingPhoto = null
        if (!ok) { f.delete(); return }
        val label = _state.value.form.title.ifBlank { _state.value.form.kind.label }
        content.adoptPhoto(f, label)?.let { stored -> _state.update { s -> s.copy(form = s.form.copy(file = stored, title = s.form.title.ifBlank { s.form.kind.label })) } }
    }

    fun removeFile() = edit { it.copy(file = null) }

    fun fileFor(f: StoredFile): File = content.fileFor(f)

    fun save() {
        val f = _state.value.form
        val target = f.target ?: return
        if (!f.canSave) return
        viewModelScope.launch {
            content.saveDocument(
                TravelDocument(
                    id = existing?.id ?: 0,
                    tripId = target.tripId, flightId = target.flightId, stayId = target.stayId, planId = target.planId,
                    kind = f.kind, title = f.title.trim(),
                    reference = f.reference.trim().ifEmpty { null }, phone = f.phone.trim().ifEmpty { null },
                    expiresOn = f.expiresOn, notes = f.notes.trim().ifEmpty { null }, file = f.file,
                    createdAt = existing?.createdAt ?: clock.now(),
                ),
            )
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() {
        val id = existing?.id ?: return
        viewModelScope.launch { content.deleteDocument(id); _state.update { it.copy(done = true) } }
    }
}
