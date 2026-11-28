package dev.waypoint.data.providers.aeroapi

import dev.waypoint.core.model.AirportPoint
import dev.waypoint.core.model.ApiCallLog
import dev.waypoint.data.providers.AirportDirectory
import dev.waypoint.data.providers.ApiUsageRecorder
import java.time.ZoneId

internal object Fixtures {
    fun read(name: String): String =
        requireNotNull(javaClass.classLoader!!.getResource("aeroapi/$name")) { "missing fixture $name" }.readText()
}

internal class FakeDirectory : AirportDirectory {
    private val perth = AirportPoint("PER", "YPPH", "Perth Airport", "Perth", ZoneId.of("Australia/Perth"))
    private val manila = AirportPoint("MNL", "RPLL", "Ninoy Aquino Intl", "Manila", ZoneId.of("Asia/Manila"))
    private val cebu = AirportPoint("CEB", "RPVM", "Mactan-Cebu Intl", "Cebu", ZoneId.of("Asia/Manila"))
    private val all = listOf(perth, manila, cebu)
    override suspend fun point(code: String): AirportPoint? = all.firstOrNull { it.iata == code || it.icao == code }
}

internal class RecordingUsage : ApiUsageRecorder {
    val logs = mutableListOf<ApiCallLog>()
    override suspend fun record(log: ApiCallLog) { logs += log }
}
