package dev.waypoint.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.waypoint.core.designsystem.component.Overline
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.CabinClass
import dev.waypoint.core.model.SeatType
import dev.waypoint.core.model.SeatTypeSource

/** Editable booking fields; converts to/from [Booking]. */
@Immutable
data class BookingDraft(
    val reference: String = "",
    val seat: String = "",
    val cabin: CabinClass = CabinClass.UNKNOWN,
    val seatType: SeatType = SeatType.UNKNOWN,
    val seatTypeSetByUser: Boolean = false,
    val notes: String = "",
    val leaveBuffer: String = "",
    val drive: String = "",
) {
    fun toBooking(flightId: Long, base: Booking? = null) = (base ?: Booking(flightId)).copy(
        flightId = flightId,
        bookingReference = reference.trim().uppercase().ifEmpty { null },
        seat = seat.trim().uppercase().ifEmpty { null },
        cabinClass = cabin,
        seatType = seatType,
        seatTypeSource = if (seatTypeSetByUser) SeatTypeSource.USER else SeatTypeSource.INFERRED,
        notes = notes.trim().ifEmpty { null },
        leaveBufferMinutes = leaveBuffer.toIntOrNull(),
        driveMinutes = drive.toIntOrNull(),
    )

    companion object {
        fun from(b: Booking?) = if (b == null) BookingDraft() else BookingDraft(
            reference = b.bookingReference.orEmpty(),
            seat = b.seat.orEmpty(),
            cabin = b.cabinClass,
            seatType = b.seatType,
            seatTypeSetByUser = b.seatTypeSource == SeatTypeSource.USER,
            notes = b.notes.orEmpty(),
            leaveBuffer = b.leaveBufferMinutes?.toString().orEmpty(),
            drive = b.driveMinutes?.toString().orEmpty(),
        )
    }
}

@Composable
fun BookingForm(draft: BookingDraft, onChange: (BookingDraft) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                value = draft.reference,
                onValueChange = { onChange(draft.copy(reference = it.take(8))) },
                label = { Text("Booking ref") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = draft.seat,
                onValueChange = { onChange(draft.copy(seat = it.take(4))) },
                label = { Text("Seat") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.weight(1f),
            )
        }
        Overline("Cabin")
        ChipRow(CabinClass.entries.filter { it != CabinClass.UNKNOWN }, draft.cabin, { it.label() }) {
            onChange(draft.copy(cabin = if (draft.cabin == it) CabinClass.UNKNOWN else it))
        }
        Overline("Seat type")
        ChipRow(SeatType.entries.filter { it != SeatType.UNKNOWN }, draft.seatType.takeIf { draft.seatTypeSetByUser }, { it.label() }) {
            val clear = draft.seatTypeSetByUser && draft.seatType == it
            onChange(draft.copy(seatType = if (clear) SeatType.UNKNOWN else it, seatTypeSetByUser = !clear))
        }
        Text(
            if (draft.seatTypeSetByUser) "Set by you" else "Leave unselected to infer from seat letter + aircraft",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = dev.waypoint.core.designsystem.theme.WaypointTheme.colors.textTertiary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                value = draft.leaveBuffer,
                onValueChange = { onChange(draft.copy(leaveBuffer = it.filter(Char::isDigit).take(3))) },
                label = { Text("At airport (min)") },
                placeholder = { Text("default") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = draft.drive,
                onValueChange = { onChange(draft.copy(drive = it.filter(Char::isDigit).take(3))) },
                label = { Text("Drive (min)") },
                placeholder = { Text("default") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = draft.notes,
            onValueChange = { onChange(draft.copy(notes = it)) },
            label = { Text("Notes (baggage, meals, parking…)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun <T> ChipRow(items: List<T>, selected: T?, label: (T) -> String, onClick: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
        items.forEach { item ->
            FilterChip(selected = item == selected, onClick = { onClick(item) }, label = { Text(label(item)) })
        }
    }
}

fun CabinClass.label() = when (this) {
    CabinClass.ECONOMY -> "Economy"
    CabinClass.PREMIUM_ECONOMY -> "Premium"
    CabinClass.BUSINESS -> "Business"
    CabinClass.FIRST -> "First"
    CabinClass.UNKNOWN -> "—"
}

fun SeatType.label() = when (this) {
    SeatType.WINDOW -> "Window"
    SeatType.MIDDLE -> "Middle"
    SeatType.AISLE -> "Aisle"
    SeatType.UNKNOWN -> "—"
}
