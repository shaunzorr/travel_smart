package dev.waypoint.core.data

import com.google.common.truth.Truth.assertThat
import dev.waypoint.core.data.backup.BAirport
import dev.waypoint.core.data.backup.BFlight
import dev.waypoint.core.data.backup.BTrip
import dev.waypoint.core.data.backup.BackupCodec
import dev.waypoint.core.data.backup.BackupCodec.DecodeResult
import dev.waypoint.core.data.backup.BackupDocument
import org.junit.Test

class BackupCodecTest {
    private val pw = "correct horse".toCharArray()
    private val doc = BackupDocument(
        createdAtEpochMs = 1,
        trips = listOf(BTrip(1, "Manila March")),
        flights = listOf(
            BFlight(
                tripId = 1, airlineIata = "PR", airlineIcao = "PAL", flightNumber = "218", operatingIdent = null, codeshares = listOf("QF4218"),
                localDepartureDate = "2026-03-10", origin = BAirport("PER", "YPPH", "Perth", "Perth", "Australia/Perth"),
                destination = BAirport("MNL", "RPLL", "NAIA", "Manila", "Asia/Manila"), status = "ARRIVED",
                depScheduled = 1, depEstimated = null, depActual = 2, arrScheduled = 3, arrEstimated = null, arrActual = 4,
                actualTakeoff = null, actualLanding = null, depTerminal = "1", depGate = "52", arrTerminal = null, arrGate = null,
                baggageBelt = "7", aircraftType = "A321", registration = "RP-C9930", divertedTo = null, providerId = "aeroapi",
                providerFlightId = "X", lastPolledAt = null, catchUpPolledAt = null, isManualEntry = false, isHistorical = true, createdAt = 0,
            ),
        ),
    )
    private val fastIterations = 10_000 // tests only; real backups use DEFAULT_ITERATIONS

    @Test fun `round trip`() {
        val bytes = BackupCodec.encode(doc, pw, fastIterations)
        val r = BackupCodec.decode(bytes, pw) as DecodeResult.Ok
        assertThat(r.document).isEqualTo(doc)
    }

    @Test fun `ciphertext does not leak plaintext`() {
        val bytes = BackupCodec.encode(doc, pw, fastIterations)
        assertThat(String(bytes, Charsets.ISO_8859_1)).doesNotContain("RP-C9930")
        assertThat(String(bytes, Charsets.ISO_8859_1)).doesNotContain("Manila")
    }

    @Test fun `wrong password`() {
        val bytes = BackupCodec.encode(doc, pw, fastIterations)
        assertThat(BackupCodec.decode(bytes, "wrong password".toCharArray())).isEqualTo(DecodeResult.WrongPasswordOrCorrupt)
    }

    @Test fun `tampered body or header fails authentication`() {
        val bytes = BackupCodec.encode(doc, pw, fastIterations)
        val body = bytes.copyOf().also { it[it.size - 5] = (it[it.size - 5].toInt() xor 1).toByte() }
        assertThat(BackupCodec.decode(body, pw)).isEqualTo(DecodeResult.WrongPasswordOrCorrupt)
        val salt = bytes.copyOf().also { it[12] = (it[12].toInt() xor 1).toByte() }
        assertThat(BackupCodec.decode(salt, pw)).isEqualTo(DecodeResult.WrongPasswordOrCorrupt)
    }

    @Test fun `not a backup`() {
        assertThat(BackupCodec.decode("hello world, definitely not a backup file".toByteArray(), pw)).isEqualTo(DecodeResult.NotABackup)
        assertThat(BackupCodec.decode(ByteArray(3), pw)).isEqualTo(DecodeResult.NotABackup)
    }

    @Test fun `each export is unique (fresh salt and iv)`() {
        assertThat(BackupCodec.encode(doc, pw, fastIterations)).isNotEqualTo(BackupCodec.encode(doc, pw, fastIterations))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `short passwords are rejected`() {
        BackupCodec.encode(doc, "short".toCharArray(), fastIterations)
    }
}
