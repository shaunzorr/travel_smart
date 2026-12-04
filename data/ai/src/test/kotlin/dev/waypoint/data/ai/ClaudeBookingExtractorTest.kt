package dev.waypoint.data.ai

import com.google.common.truth.Truth.assertThat
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test

/** Runs the real SDK against a local fake API: checks the request we send and how replies are handled. */
class ClaudeBookingExtractorTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private var lastBody: String = ""
    private var lastHeaders: Map<String, List<String>> = emptyMap()
    private var status = 200
    private var reply = ""

    init {
        server.createContext("/") { ex ->
            lastBody = ex.requestBody.readBytes().decodeToString()
            lastHeaders = ex.requestHeaders.mapKeys { it.key.lowercase() }
            val bytes = reply.toByteArray()
            ex.responseHeaders.add("content-type", "application/json")
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @After fun stop() = server.stop(0)

    private val extractor = ClaudeBookingExtractor("http://127.0.0.1:${server.address.port}")

    private fun message(text: String, stop: String = "end_turn") = """
        {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5","stop_reason":"$stop","stop_sequence":null,
         "content":[{"type":"text","text":${Json.encodeToString(kotlinx.serialization.serializer<String>(), text)}}],
         "usage":{"input_tokens":4200,"output_tokens":600}}
    """.trimIndent()

    @Test fun `sends Opus 5_5 with the schema, fallbacks and the file, and parses the reply`() = runBlocking<Unit> {
        reply = message("""{"tripName":"Tokyo","flights":[],"stays":[{"kind":"HOTEL","name":"Gracery","address":"","city":"Tokyo","timeZone":"Asia/Tokyo","checkIn":"2026-12-10","checkOut":"2026-12-17","checkInTime":"14:00","checkOutTime":"11:00","confirmation":"GR8812","phone":""}],"plans":[],"documents":[],"notes":""}""")
        val pdf = "%PDF-1.4 fake".toByteArray()
        val r = extractor.extract("sk-ant-api03-test", listOf(ImportPart.File(pdf, "application/pdf", "c.pdf"), ImportPart.Text("Fwd: your booking")), LocalDate.of(2026, 12, 1))

        assertThat(r).isInstanceOf(ExtractResult.Ok::class.java)
        r as ExtractResult.Ok
        assertThat(r.itinerary.stays.single().confirmation).isEqualTo("GR8812")
        assertThat(r.inputTokens).isEqualTo(4200)

        val body = Json.parseToJsonElement(lastBody).jsonObject
        assertThat(body["model"]!!.jsonPrimitive.content).isEqualTo("claude-opus-5-5")
        assertThat(body["fallbacks"]!!.jsonPrimitive.content).isEqualTo("default")
        val output = body["output_config"]!!.jsonObject
        assertThat(output["effort"]!!.jsonPrimitive.content).isEqualTo("medium")
        val format = output["format"]!!.jsonObject
        assertThat(format["type"]!!.jsonPrimitive.content).isEqualTo("json_schema")
        assertThat((format["schema"] as JsonObject)["additionalProperties"].toString()).isEqualTo("false")
        val content = body["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        assertThat(content.map { it.jsonObject["type"]!!.jsonPrimitive.content }).containsExactly("document", "text").inOrder()
        assertThat(content.last().jsonObject["text"]!!.jsonPrimitive.content).contains("2026-12-01")
        assertThat(lastHeaders["anthropic-beta"].orEmpty().joinToString()).contains("server-side-fallback-2026-07-01")
        // SDK 3.x sends every static key, API keys included, as a bearer token.
        assertThat(lastHeaders["authorization"]).containsExactly("Bearer sk-ant-api03-test")
    }

    @Test fun `refusal and bad key become readable results`() = runBlocking<Unit> {
        reply = message("", stop = "refusal")
        assertThat(extractor.extract("k", listOf(ImportPart.Text("x")), LocalDate.now())).isInstanceOf(ExtractResult.Refused::class.java)
        status = 401
        reply = """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""
        val r = extractor.extract("k", listOf(ImportPart.Text("x")), LocalDate.now())
        assertThat((r as ExtractResult.Failed).reason).isEqualTo(ExtractResult.Reason.BAD_KEY)
        status = 400
        reply = """{"type":"error","error":{"type":"invalid_request_error","message":"Schema is too complex for compilation"}}"""
        val bad = extractor.extract("k", listOf(ImportPart.Text("x")), LocalDate.now()) as ExtractResult.Failed
        assertThat(bad.message).contains("Schema is too complex")
    }
}
