package dev.waypoint.feature.trips.stay

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.data.repository.SettingsRepository
import dev.waypoint.core.data.repository.TripRepository
import dev.waypoint.core.domain.trips.StayPlace
import dev.waypoint.core.domain.trips.StaySuggestions
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StayKind
import dev.waypoint.feature.trips.StayEditDestination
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

data class StayForm(
    val kind: StayKind = StayKind.HOTEL,
    val name: String = "",
    val address: String = "",
    val checkIn: LocalDate = LocalDate.now(),
    val checkOut: LocalDate = LocalDate.now().plusDays(1),
    val checkInTime: LocalTime? = null,
    val checkOutTime: LocalTime? = null,
    val place: StayPlace? = null,
    val confirmation: String = "",
    val phone: String = "",
    val link: String = "",
    val notes: String = "",
) {
    val nights: Long get() = java.time.temporal.ChronoUnit.DAYS.between(checkIn, checkOut)
    val error: String? get() = when {
        name.isBlank() -> null // the Save button is disabled instead
        nights <= 0 -> "Check-out must be after check-in"
        else -> null
    }
    val canSave: Boolean get() = name.isNotBlank() && nights > 0
}

data class StayEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val form: StayForm = StayForm(),
    val places: List<StayPlace> = emptyList(),
    val use24Hour: Boolean = false,
    /** Set once saved or deleted: the screen closes. */
    val done: Boolean = false,
)

@HiltViewModel
class StayEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val trips: TripRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val dest = savedState.toRoute<StayEditDestination>()
    private var existing: Stay? = null
    private val _state = MutableStateFlow(StayEditUiState())
    val state: StateFlow<StayEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val overview = trips.observeOverview(dest.tripId).first()
            val legs = overview?.trip?.legs?.map { it.flight }.orEmpty()
            val stays = overview?.trip?.stays.orEmpty()
            val phone = ZoneId.systemDefault()
            var places = StaySuggestions.places(legs)
            val stay = dest.stayId.takeIf { it != 0L }?.let { trips.stay(it) }
            existing = stay
            val form = if (stay != null) {
                val place = places.firstOrNull { it.zone == stay.timeZone } ?: StayPlace(stay.timeZone.id.substringAfter('/').replace('_', ' '), stay.timeZone)
                StayForm(
                    stay.kind, stay.name, stay.address.orEmpty(), stay.checkIn, stay.checkOut, stay.checkInTime, stay.checkOutTime, place,
                    stay.confirmation.orEmpty(), stay.phone.orEmpty(), stay.link.orEmpty(), stay.notes.orEmpty(),
                )
            } else {
                val today = LocalDate.now(phone)
                val d = overview?.let { StaySuggestions.defaults(legs, it.summary, stays, today) }
                StayForm(checkIn = d?.checkIn ?: today, checkOut = d?.checkOut ?: today.plusDays(1), place = d?.place ?: places.lastOrNull())
            }
            form.place?.let { p -> if (places.none { it == p }) places = places + p }
            if (places.none { it.zone == phone }) places = places + StayPlace("This phone's time zone (${phone.id})", phone)
            _state.value = StayEditUiState(
                loading = false,
                isNew = stay == null,
                form = form,
                places = places,
                use24Hour = settings.settings.first().use24HourClock,
            )
        }
    }

    fun edit(change: (StayForm) -> StayForm) = _state.update { it.copy(form = change(it.form)) }

    /** Moving check-in keeps the stay length, so changing the arrival day doesn't need two edits. */
    fun setCheckIn(date: LocalDate) = edit { f ->
        val nights = f.nights.coerceAtLeast(1)
        f.copy(checkIn = date, checkOut = if (f.checkOut.isAfter(date)) f.checkOut else date.plusDays(nights))
    }

    fun save() {
        val f = _state.value.form
        if (!f.canSave) return
        viewModelScope.launch {
            val zone = f.place?.zone ?: ZoneId.systemDefault()
            trips.saveStay(
                Stay(
                    id = existing?.id ?: 0,
                    tripId = dest.tripId,
                    kind = f.kind,
                    name = f.name.trim(),
                    address = f.address.trim().ifEmpty { null },
                    checkIn = f.checkIn,
                    checkOut = f.checkOut,
                    checkInTime = f.checkInTime,
                    checkOutTime = f.checkOutTime,
                    timeZone = zone,
                    confirmation = f.confirmation.trim().ifEmpty { null },
                    phone = f.phone.trim().ifEmpty { null },
                    link = f.link.trim().ifEmpty { null },
                    notes = f.notes.trim().ifEmpty { null },
                    createdAt = existing?.createdAt ?: clock.now(),
                ),
            )
            _state.update { it.copy(done = true) }
        }
    }

    fun delete() {
        val id = existing?.id ?: return
        viewModelScope.launch {
            trips.deleteStay(id)
            _state.update { it.copy(done = true) }
        }
    }
}
