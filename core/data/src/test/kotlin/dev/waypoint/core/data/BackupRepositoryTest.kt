package dev.waypoint.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.common.time.FixedAppClock
import dev.waypoint.core.data.backup.BackupCodec
import dev.waypoint.core.data.backup.BackupRepository
import dev.waypoint.core.data.tracking.RefreshOutcome
import dev.waypoint.core.data.tracking.TrackingController
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.user.WaypointDatabase
import dev.waypoint.core.database.user.entity.TripEntity
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.Booking
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.ChecklistItem
import dev.waypoint.core.model.DocumentKind
import dev.waypoint.core.model.Plan
import dev.waypoint.core.model.PlanKind
import dev.waypoint.core.model.Stay
import dev.waypoint.core.model.StoredFile
import dev.waypoint.core.model.TravelDocument
import dev.waypoint.core.model.StayKind
import java.time.LocalTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FixedAppClock(Instant.parse("2026-03-20T00:00:00Z"))
    private val noTracking = object : TrackingController {
        override fun reschedule() = Unit
        override suspend fun refresh(flightId: Long) = RefreshOutcome.Updated(0)
        override fun onAppForeground() = Unit
    }

    private fun db() = Room.inMemoryDatabaseBuilder(context, WaypointDatabase::class.java).allowMainThreadQueries().build()
    private fun repo(db: WaypointDatabase) = BackupRepository(db, clock) { noTracking }

    @Test fun `export then restore into an empty phone, then restore again skips duplicates`() = runTest {
        val source = db()
        val tripId = source.tripDao().insert(TripEntity(name = "Manila March"))
        val dep = Instant.parse("2026-03-10T15:55:00Z")
        val flight = Flight(
            tripId = tripId,
            ident = FlightIdent("PR", "PAL", "218"),
            localDepartureDate = LocalDate.of(2026, 3, 10),
            origin = AirportPoint("PER", "YPPH", "Perth", "Perth", ZoneId.of("Australia/Perth")),
            destination = AirportPoint("MNL", "RPLL", "NAIA", "Manila", ZoneId.of("Asia/Manila")),
            live = FlightLiveData(FlightStatus.ARRIVED, EventTimes(dep, actual = dep), EventTimes(dep.plusSeconds(19500)), registration = "RP-C9930"),
            isHistorical = true,
            createdAt = dep,
        )
        val id = source.flightDao().insert(flight.toEntity())
        source.bookingDao().upsert(Booking(id, bookingReference = "ABC123", seat = "23A", driveMinutes = 40).toEntity())
        // A number-less history entry survives too.
        source.flightDao().insert(flight.copy(ident = null, tripId = null, localDepartureDate = LocalDate.of(2019, 5, 1)).toEntity())
        source.stayDao().insert(
            Stay(
                tripId = tripId, kind = StayKind.RENTAL, name = "Makati loft", address = "Salcedo Village",
                checkIn = LocalDate.of(2026, 3, 10), checkOut = LocalDate.of(2026, 3, 14), checkInTime = LocalTime.of(16, 0),
                timeZone = ZoneId.of("Asia/Manila"), confirmation = "HMX9", createdAt = dep,
            ).toEntity(),
        )

        source.planDao().insert(
            Plan(tripId = tripId, kind = PlanKind.CAR_RENTAL, title = "Hertz", startDate = LocalDate.of(2026, 3, 11), timeZone = ZoneId.of("Asia/Manila"), createdAt = dep).toEntity(),
        )
        source.documentDao().insert(
            TravelDocument(tripId = tripId, kind = DocumentKind.INSURANCE, title = "World Nomads", reference = "POL-77", phone = "+61 2 0000",
                file = StoredFile("x.pdf", "policy.pdf", "application/pdf", 10), createdAt = dep).toEntity(),
        )
        source.documentDao().insert(TravelDocument(flightId = id, kind = DocumentKind.BOARDING_PASS, title = "BP", createdAt = dep).toEntity())
        source.checklistDao().insertAll(listOf(ChecklistItem(tripId = tripId, text = "Adapter", section = "Tech").toEntity()))

        val bytes = repo(source).export("correct horse".toCharArray())
        val doc = (BackupCodec.decode(bytes, "correct horse".toCharArray()) as BackupCodec.DecodeResult.Ok).document

        val target = db()
        val first = repo(target).restore(doc)
        assertThat(first.added).isEqualTo(2)
        val restored = target.flightDao().getAll().map { it.toModel() }
        val pr = restored.single { it.ident != null }
        assertThat(pr.live.registration).isEqualTo("RP-C9930")
        assertThat(pr.tripId).isNotNull()
        assertThat(target.tripDao().getAll().single().name).isEqualTo("Manila March")
        val booking = target.bookingDao().get(pr.id)!!.toModel()
        assertThat(booking.bookingReference).isEqualTo("ABC123")
        assertThat(booking.driveMinutes).isEqualTo(40)
        val stay = target.stayDao().getAll().single().toModel()
        assertThat(first.stays).isEqualTo(1)
        assertThat(stay.tripId).isEqualTo(pr.tripId)
        assertThat(stay.kind).isEqualTo(StayKind.RENTAL)
        assertThat(stay.checkInTime).isEqualTo(LocalTime.of(16, 0))
        assertThat(stay.nights).isEqualTo(4)

        assertThat(target.planDao().getAll().single().title).isEqualTo("Hertz")
        val docs = target.documentDao().getAll().map { it.toModel() }
        assertThat(docs).hasSize(2)
        val insurance = docs.single { it.kind == DocumentKind.INSURANCE }
        assertThat(insurance.reference).isEqualTo("POL-77")
        assertThat(insurance.file).isNull()
        assertThat(insurance.notes).contains("policy.pdf")
        assertThat(docs.single { it.kind == DocumentKind.BOARDING_PASS }.flightId).isEqualTo(pr.id)
        assertThat(target.checklistDao().getAll().single().text).isEqualTo("Adapter")

        val second = repo(target).restore(doc)
        assertThat(second.added).isEqualTo(0)
        assertThat(second.skippedDuplicates).isEqualTo(2)
        assertThat(target.flightDao().getAll()).hasSize(2)
        assertThat(target.tripDao().getAll()).hasSize(1)
        assertThat(second.stays).isEqualTo(0)
        assertThat(target.stayDao().getAll()).hasSize(1)
        assertThat(target.planDao().getAll()).hasSize(1)
        assertThat(target.documentDao().getAll()).hasSize(2)
        assertThat(target.checklistDao().getAll()).hasSize(1)
    }
}
