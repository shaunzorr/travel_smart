package dev.waypoint.data.ai

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import org.junit.Test

class ItinerarySchemaTest {
    /** Structured outputs reject objects that allow extra keys or leave keys optional. */
    @Suppress("UNCHECKED_CAST")
    private fun walk(node: Any?, path: String, visit: (Map<String, Any>, String) -> Unit) {
        when (node) {
            is Map<*, *> -> {
                val m = node as Map<String, Any>
                if (m["type"] == "object") visit(m, path)
                m.forEach { (k, v) -> walk(v, "$path.$k", visit) }
            }
            is List<*> -> node.forEachIndexed { i, v -> walk(v, "$path[$i]", visit) }
        }
    }

    @Test fun `every object is closed and requires all its keys`() {
        var objects = 0
        walk(ItinerarySchema.schema, "$") { obj, path ->
            objects++
            assertWithMessage("$path additionalProperties").that(obj["additionalProperties"]).isEqualTo(false)
            @Suppress("UNCHECKED_CAST") val props = (obj["properties"] as Map<String, Any>).keys
            assertWithMessage("$path required").that(obj["required"] as List<*>).containsExactlyElementsIn(props)
        }
        assertThat(objects).isEqualTo(5) // root, flight, stay, plan, document
    }

    @Test fun `schema has no constraints structured outputs reject`() {
        val text = ItinerarySchema.schema.toString()
        listOf("minimum", "maximum", "minLength", "maxLength", "pattern", "multipleOf").forEach { assertThat(text).doesNotContain("$it=") }
    }

    @Test fun `parses a typical reply and keeps nulls as nulls`() {
        val reply = """
            {"tripName":"Tokyo","flights":[{"airline":"PR","flightNumber":"428","date":"2026-12-10","from":"MNL","to":"NRT",
             "departureTime":"11:30","arrivalDate":null,"arrivalTime":"16:40","bookingReference":"ABC123","seat":null,"cabin":"ECONOMY"}],
             "stays":[{"kind":"HOTEL","name":"Hotel Gracery Shinjuku","address":"1-19-1 Kabukicho","city":"Tokyo","timeZone":"Asia/Tokyo",
             "checkIn":"2026-12-10","checkOut":"2026-12-17","checkInTime":"14:00","checkOutTime":"11:00","confirmation":"GR8812","phone":null}],
             "plans":[],"document":{"kind":"BOOKING","title":"Gracery confirmation","reference":"GR8812","phone":null,"expiresOn":null},"notes":null}
        """.trimIndent()
        val it = Json { ignoreUnknownKeys = true }.decodeFromString<ExtractedItinerary>(reply)
        assertThat(it.flights.single().arrivalDate).isNull()
        assertThat(it.stays.single().checkInTime).isEqualTo("14:00")
        assertThat(it.document?.reference).isEqualTo("GR8812")
        assertThat(it.isEmpty).isFalse()
    }
}
