package dev.waypoint.feature.trips.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripContentRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.domain.trips.StayPlace
import dev.waypoint.core.domain.trips.StaySuggestions
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.PlanKind
import dev.waypoint.feature.trips.PlanEditDestination
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanForm(
    val kind: PlanKind = PlanKind.ACTIVITY,
    val title: String = "",
    val startDate: LocalDate = LocalDate.now(),
    val startTime: LocalTime? = null,
    val endDate: LocalDate? = null,
    val endTime: LocalTime? = null,
    val place: StayPlace? = null,
    val location: String = "",
    val endLocation: String = "",
    val confirmation: String = "",
    val phone: String = "",
    val link: String = "",
    val notes: String = "",
) {
    val error: String? get() = endDate?.let { e ->
        val endsBefore = e.isBefore(startDate) || (e == startDate && endTime != null && startTime != null && endTime.isBefore(startTime))
        if (endsBefore) "The end is before the start" else null
    }
    val canSave: Boolean get() = title.isNotBlank() && error == null
}

data class PlanEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val form: PlanForm = PlanForm(),
    val places: List<StayPlace> = emptyList(),
    val use24Hour: Boolean = false,
    val done: Boolean = false,
)

@HiltViewModel
class PlanEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val trips: TripRepository,
    private val content: TripContentRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val dest = savedState.toRoute<PlanEditDestination>()
    private var existing: Plan? = null
    private val _state = MutableStateFlow(PlanEditUiState())
    val state: StateFlow<PlanEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val overview = trips.observeOverview(dest.tripId).first()
            var places = StaySuggestions.places(overview?.trip?.legs?.map { it.flight }.orEmpty())
            val plan = dest.planId.takeIf { it != 0L }?.let { content.plan(it) }
            existing = plan
            val phone = ZoneId.systemDefault()
            val form = if (plan != null) {
                val place = places.firstOrNull { it.zone == plan.timeZone } ?: StayPlace(plan.timeZone.id.substringAfter('/').replace('_', ' '), plan.timeZone)
                PlanForm(
                    plan.kind, plan.title, plan.startDate, plan.startTime, plan.endDate, plan.endTime, place,
                    plan.location.orEmpty(), plan.endLocation.orEmpty(), plan.confirmation.orEmpty(), plan.phone.orEmpty(), plan.link.orEmpty(), plan.notes.orEmpty(),
                )
            } else {
                // Default to the trip's first day (or today) in the destination city.
                val start = overview?.summary?.start?.takeIf { !it.isBefore(LocalDate.now(phone)) } ?: LocalDate.now(phone)
                PlanForm(startDate = start, place = places.getOrNull(1) ?: places.firstOrNull())
            }
            form.place?.let { p -> if (places.none { it == p }) places = places + p }
            if (places.none { it.zone == phone }) places = places + StayPlace("This phone's time zone (${phone.id})", phone)
            _state.value = PlanEditUiState(false, plan == null, form, places, settings.settings.first().use24HourClock)
        }
    }

    fun edit(change: (PlanForm) -> PlanForm) = _state.update { it.copy(form = change(it.form)) }

    fun save() {
        val f = _state.value.form
        if (!f.canSave) return
        viewModelScope.launch {
            content.savePlan(
                Plan(
                    id = existing?.id ?: 0, tripId = dest.tripId, kind = f.kind, title = f.title.trim(),
                    startDate = f.startDate, startTime = f.startTime, endDate = f.endDate, endTime = f.endTime.takeIf { f.endDate != null },
                    timeZone = f.place?.zone ?: ZoneId.systemDefault(),
                    location = f.location.trim().ifEmpty { null },
                    endLocation = f.endLocation.trim().ifEmpty { null }.takeIf { f.kind.isTransport },
                    confirmation = f.confirmation.trim().ifEmpty { null }, phone = f.phone.trim().ifEmpty { null },
                    link = f.link.trim().ifEmpty { null }, notes = f.notes.trim().ifEmpty { null },
                    createdAt = existing?.createdAt ?: clock.now(),
                ),
            )
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() {
        val id = existing?.id ?: return
        viewModelScope.launch { content.deletePlan(id); _state.update { it.copy(done = true) } }
    }
}
