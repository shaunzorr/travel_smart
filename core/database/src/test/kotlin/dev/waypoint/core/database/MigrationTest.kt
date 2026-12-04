package dev.waypoint.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.database.user.WaypointDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Real users have v1 data on their phones: every migration must keep it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), WaypointDatabase::class.java)

    @Test fun `v1 to v2 keeps flights and defaults is_historical to false`() {
        helper.createDatabase(DB, 1).apply {
            execSQL(
                """INSERT INTO flights (id, trip_id, airline_iata, airline_icao, flight_number, operating_ident, codeshares,
                   local_departure_date, origin_iata, origin_icao, origin_name, origin_city, origin_time_zone,
                   dest_iata, dest_icao, dest_name, dest_city, dest_time_zone, live_status, live_dep_scheduled,
                   provider_id, provider_flight_id, is_manual_entry, created_at)
                   VALUES (1, NULL, 'PR', 'PAL', '218', NULL, 'QF4218', '2026-03-10', 'PER', 'YPPH', 'Perth', 'Perth',
                   'Australia/Perth', 'MNL', 'RPLL', 'NAIA', 'Manila', 'Asia/Manila', 'DELAYED', 1773158100000,
                   'aeroapi', 'PAL218-1', 0, 1773000000000)""",
            )
            execSQL("INSERT INTO bookings (flight_id, booking_reference, seat, cabin_class, seat_type, seat_type_source, notes, notify_changes, notify_inbound, notify_live) VALUES (1, 'ABC123', '23A', 'ECONOMY', 'WINDOW', 'INFERRED', NULL, 1, 1, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 2, true)
        db.query("SELECT flight_number, is_historical, live_status FROM flights WHERE id = 1").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("218")
            assertThat(c.getInt(1)).isEqualTo(0)
            assertThat(c.getString(2)).isEqualTo("DELAYED")
        }
        db.query("SELECT booking_reference FROM bookings WHERE flight_id = 1").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("ABC123")
        }
        // flight_number is now nullable.
        db.execSQL("UPDATE flights SET flight_number = NULL WHERE id = 1")
        db.close()
    }

    @Test fun `v2 to v3 keeps bookings and adds empty leave overrides`() {
        helper.createDatabase(DB3, 2).apply {
            execSQL(
                """INSERT INTO flights (id, airline_iata, flight_number, codeshares, local_departure_date, origin_iata,
                   origin_time_zone, dest_iata, dest_time_zone, live_status, is_manual_entry, is_historical, created_at)
                   VALUES (1, 'PR', '218', '', '2026-03-10', 'PER', 'Australia/Perth', 'MNL', 'Asia/Manila', 'SCHEDULED', 0, 0, 0)""",
            )
            execSQL("INSERT INTO bookings (flight_id, booking_reference, seat, cabin_class, seat_type, seat_type_source, notify_changes, notify_inbound, notify_live) VALUES (1, 'ABC123', '23A', 'ECONOMY', 'WINDOW', 'INFERRED', 1, 1, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB3, 3, true)
        db.query("SELECT booking_reference, leave_buffer_min, drive_min FROM bookings WHERE flight_id = 1").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("ABC123")
            assertThat(c.isNull(1)).isTrue()
            assertThat(c.isNull(2)).isTrue()
        }
        db.close()
    }

    @Test fun `v1 straight to v7`() {
        helper.createDatabase(DB13, 1).close()
        helper.runMigrationsAndValidate(DB13, 7, true).close()
    }

    @Test fun `v6 to v7 drops documents, plans and lists but keeps trips, flights and stays`() {
        helper.createDatabase(DB67, 6).apply {
            execSQL("INSERT INTO trips (id, name) VALUES (3, 'Bali')")
            execSQL(
                """INSERT INTO stays (id, trip_id, kind, name, check_in, check_out, time_zone, created_at)
                   VALUES (9, 3, 'RENTAL', 'Villa', '2027-01-02', '2027-01-09', 'Asia/Makassar', 0)""",
            )
            execSQL("INSERT INTO plans (trip_id, kind, title, start_date, time_zone, created_at) VALUES (3, 'ACTIVITY', 'Surf', '2027-01-04', 'Asia/Makassar', 0)")
            execSQL("INSERT INTO checklist_items (trip_id, text, section, done, position) VALUES (3, 'Sunscreen', '', 0, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB67, 7, true)
        db.query("SELECT name FROM stays WHERE trip_id = 3").use { c -> assertThat(c.moveToFirst()).isTrue(); assertThat(c.getString(0)).isEqualTo("Villa") }
        db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('documents', 'plans', 'checklist_items')").use { c -> assertThat(c.count).isEqualTo(0) }
        db.close()
    }

    @Test fun `v5 to v6 keeps stays, adds plans, documents and checklist that cascade`() {
        helper.createDatabase(DB56, 5).apply {
            execSQL("INSERT INTO trips (id, name) VALUES (3, 'Bali')")
            execSQL(
                """INSERT INTO stays (id, trip_id, kind, name, check_in, check_out, time_zone, created_at)
                   VALUES (9, 3, 'RENTAL', 'Villa', '2027-01-02', '2027-01-09', 'Asia/Makassar', 0)""",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(DB56, 6, true)
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO plans (trip_id, kind, title, start_date, time_zone, created_at) VALUES (3, 'ACTIVITY', 'Surf lesson', '2027-01-04', 'Asia/Makassar', 0)")
        db.execSQL("INSERT INTO documents (trip_id, stay_id, kind, title, created_at) VALUES (3, 9, 'BOOKING', 'Villa confirmation', 0)")
        db.execSQL("INSERT INTO documents (trip_id, kind, title, reference, created_at) VALUES (3, 'INSURANCE', 'Insurance', 'POL-1', 0)")
        db.execSQL("INSERT INTO checklist_items (trip_id, text, section, done, position) VALUES (3, 'Sunscreen', 'Toiletries', 0, 0)")
        db.execSQL("DELETE FROM stays WHERE id = 9")
        db.query("SELECT COUNT(*) FROM documents").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(1) }
        db.execSQL("DELETE FROM trips WHERE id = 3")
        for (t in listOf("plans", "documents", "checklist_items")) {
            db.query("SELECT COUNT(*) FROM $t").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(0) }
        }
        db.close()
    }

    @Test fun `v4 to v5 keeps trips and flights, adds stays that cascade with their trip`() {
        helper.createDatabase(DB45, 4).apply {
            execSQL("INSERT INTO trips (id, name) VALUES (7, 'Tokyo')")
            execSQL(
                """INSERT INTO flights (id, trip_id, airline_iata, flight_number, codeshares, local_departure_date, origin_iata,
                   origin_time_zone, dest_iata, dest_time_zone, live_status, is_manual_entry, is_historical, created_at)
                   VALUES (1, 7, 'PR', '428', '', '2026-12-10', 'MNL', 'Asia/Manila', 'NRT', 'Asia/Tokyo', 'SCHEDULED', 0, 0, 0)""",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(DB45, 5, true)
        db.query("SELECT trip_id FROM flights WHERE id = 1").use { c -> assertThat(c.moveToFirst()).isTrue(); assertThat(c.getLong(0)).isEqualTo(7) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            """INSERT INTO stays (trip_id, kind, name, check_in, check_out, time_zone, created_at)
               VALUES (7, 'HOTEL', 'Hotel Gracery', '2026-12-10', '2026-12-17', 'Asia/Tokyo', 0)""",
        )
        db.execSQL("DELETE FROM trips WHERE id = 7")
        db.query("SELECT COUNT(*) FROM stays").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(0) }
        db.close()
    }

    @Test fun `v3 to v4 keeps flights, manual takeoff empty`() {
        helper.createDatabase(DB34, 3).apply {
            execSQL(
                """INSERT INTO flights (id, airline_iata, flight_number, codeshares, local_departure_date, origin_iata,
                   origin_time_zone, dest_iata, dest_time_zone, live_status, is_manual_entry, is_historical, created_at)
                   VALUES (1, 'PR', '224', '', '2026-11-28', 'PER', 'Australia/Perth', 'MNL', 'Asia/Manila', 'DELAYED', 0, 0, 0)""",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(DB34, 4, true)
        db.query("SELECT flight_number, manual_takeoff_at FROM flights WHERE id = 1").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("224")
            assertThat(c.isNull(1)).isTrue()
        }
        db.close()
    }

    private companion object { const val DB = "migration-test.db"
        const val DB3 = "migration-test-3.db"
        const val DB13 = "migration-test-13.db"
        const val DB34 = "migration-test-34.db"
        const val DB45 = "migration-test-45.db"
        const val DB56 = "migration-test-56.db"
        const val DB67 = "migration-test-67.db"
    }
}
