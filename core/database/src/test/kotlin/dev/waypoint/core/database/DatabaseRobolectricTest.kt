package dev.waypoint.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.database.mapper.toEntity
import dev.waypoint.core.database.mapper.toModel
import dev.waypoint.core.database.reference.ReferenceDatabase
import dev.waypoint.core.database.user.WaypointDatabase
import dev.waypoint.core.database.user.entity.EventEntity
import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.EventTimes
import dev.waypoint.core.model.Flight
import dev.waypoint.core.model.FlightEventType
import dev.waypoint.core.model.FlightIdent
import dev.waypoint.core.model.FlightLiveData
import dev.waypoint.core.model.FlightSnapshot
import dev.waypoint.core.model.FlightStatus
import dev.waypoint.core.model.InboundFlight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Proves the shipped reference.db passes Room's schema validation (a mismatch would crash on
 * first launch) and that the user schema round-trips nested/nullable embedded data.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseRobolectricTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `bundled reference asset opens and resolves airports and aircraft`() = runTest {
        val db = Room.databaseBuilder(context, ReferenceDatabase::class.java, "ref-test.db")
            .createFromAsset(ReferenceDatabase.ASSET)
            .allowMainThreadQueries()
            .build()
        val dao = db.referenceDao()
        assertThat(dao.airportCount()).isGreaterThan(5000)
        val per = dao.airportByCode("PER")!!.toModel()
        assertThat(per.timeZone).isEqualTo(ZoneId.of("Australia/Perth"))
        assertThat(dao.airportByCode("RPLL")!!.iata).isEqualTo("MNL")
        assertThat(dao.searchAirports("MANILA", 5).map { it.iata }).contains("MNL")
        assertThat(dao.searchAirports("SIN", 5).first().iata).isEqualTo("SIN")
        assertThat(dao.aircraftType("A321")!!.layout).isEqualTo("3-3")
        assertThat(dao.airline("PR")!!.name).isEqualTo("Philippine Airlines")
        assertThat(dao.airline("PAL")!!.iata).isEqualTo("PR")
        assertThat(dao.airline("SQ")!!.name).isEqualTo("Singapore Airlines") // not the cargo arm
        assertThat(dao.majorAirportsIn(-40.0, 20.0, 100.0, 130.0, ).map { it.iata }).containsAtLeast("PER", "MNL", "SIN")
        db.close()
    }

    @Test fun `flight with inbound round-trips and poll is recorded atomically`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, WaypointDatabase::class.java).allowMainThreadQueries().build()
        val dao = db.flightDao()
        val perth = AirportPoint("PER", "YPPH", "Perth", "Perth", ZoneId.of("Australia/Perth"))
        val manila = AirportPoint("MNL", "RPLL", "NAIA", "Manila", ZoneId.of("Asia/Manila"))
        val dep = Instant.parse("2026-03-10T15:55:00Z")
        val live = FlightLiveData(
            status = FlightStatus.SCHEDULED,
            departure = EventTimes(dep, dep),
            arrival = EventTimes(dep.plusSeconds(5 * 3600)),
            departureGate = "52",
            inbound = InboundFlight("PR217", "IN1", "MNL", "Manila", FlightStatus.EN_ROUTE, EventTimes(null), EventTimes(dep.minusSeconds(3600))),
        )
        val flight = Flight(
            ident = FlightIdent("PR", "PAL", "218"),
            codeshares = listOf("QF4218"),
            localDepartureDate = LocalDate.of(2026, 3, 10),
            origin = perth,
            destination = manila,
            live = live,
            createdAt = dep.minusSeconds(86400),
        )
        val id = dao.insert(flight.toEntity())
        val loaded = dao.get(id)!!.toModel()
        assertThat(loaded.live.inbound!!.ident).isEqualTo("PR217")
        assertThat(loaded.codeshares).containsExactly("QF4218")
        assertThat(loaded.origin.timeZone).isEqualTo(perth.timeZone)

        val noInbound = loaded.copy(live = loaded.live.copy(inbound = null), lastPolledAt = dep)
        val snap = FlightSnapshot(flightId = id, polledAt = dep, providerId = "aeroapi", data = noInbound.live, flightLabel = "PR218", originZone = perth.timeZone, destinationZone = manila.timeZone)
        val ids = dao.recordPoll(
            noInbound.toEntity(),
            snap.toEntity(),
            listOf(EventEntity(flightId = id, type = FlightEventType.GATE_ASSIGNED, occurredAt = dep, oldValue = null, newValue = "52", message = "m", notified = false)),
        )
        assertThat(ids).hasSize(1)
        assertThat(dao.get(id)!!.toModel().live.inbound).isNull()
        assertThat(dao.latestSnapshot(id)!!.toModel().data.departureGate).isEqualTo("52")
        assertThat(dao.getTrackable(0)).hasSize(1)
        db.close()
    }
}
