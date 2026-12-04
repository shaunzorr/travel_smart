package dev.waypoint.data.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.ContentTooLargeException
import com.anthropic.errors.OverloadedException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaBase64PdfSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaPlainTextSource
import com.anthropic.models.beta.messages.BetaRequestDocumentBlock
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import java.time.Duration
import java.time.LocalDate
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Claude Opus 5.5 with structured outputs: the reply is guaranteed to match [ItinerarySchema],
 * so parsing can't fail on a well-formed answer. Requests go straight from the phone to the
 * Claude API with the user's key; nothing passes through a server of ours.
 */
@Singleton
class ClaudeBookingExtractor internal constructor(private val baseUrl: String?) : BookingExtractor {
    @Inject constructor() : this(null)

    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var cached: Pair<String, AnthropicClient>? = null

    private fun client(apiKey: String): AnthropicClient = cached?.takeIf { it.first == apiKey }?.second
        ?: AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(Duration.ofMinutes(3))
            .apply { baseUrl?.let { baseUrl(it) } }
            .build().also { cached = apiKey to it }

    override suspend fun extract(apiKey: String, parts: List<ImportPart>, today: LocalDate): ExtractResult = withContext(Dispatchers.IO) {
        val sharedText = parts.filterIsInstance<ImportPart.Text>().joinToString("\n\n") { it.text }.trim().ifEmpty { null }
        val blocks = parts.filterIsInstance<ImportPart.File>().mapNotNull(::block) +
            BetaContentBlockParam.ofText(ItinerarySchema.userText(today, sharedText))
        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(16_000L)
            .system(ItinerarySchema.system)
            // Opus 5.5 always thinks; medium is its default, set explicitly so it doesn't drift.
            .outputConfig(
                BetaOutputConfig.builder()
                    .effort(BetaOutputConfig.Effort.MEDIUM)
                    .format(BetaJsonOutputFormat.builder().schema(schema()).build())
                    .build(),
            )
            // If a safety classifier declines, the API retries on a suitable model instead of failing.
            .addBeta(FALLBACK_BETA)
            .fallbacksDefault()
            .addUserMessageOfContentBlockParams(blocks)
            .build()
        try {
            val response = client(apiKey).beta().messages().create(params)
            when (response.stopReason().orElse(null)) {
                BetaStopReason.REFUSAL -> ExtractResult.Refused("Claude declined to read this document.")
                BetaStopReason.MAX_TOKENS -> ExtractResult.Failed(ExtractResult.Reason.UNREADABLE, "The document was too long to read in one go. Try sharing just the confirmation pages.")
                else -> {
                    val text = response.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
                    val itinerary = runCatching { json.decodeFromString<ExtractedItinerary>(text) }.getOrNull()
                        ?: return@withContext ExtractResult.Failed(ExtractResult.Reason.UNREADABLE, "Couldn't understand the reply. Try again.")
                    ExtractResult.Ok(itinerary, response.usage().inputTokens(), response.usage().outputTokens())
                }
            }
        } catch (e: UnauthorizedException) {
            ExtractResult.Failed(ExtractResult.Reason.BAD_KEY, "Claude rejected the API key. Check it in Settings.")
        } catch (e: PermissionDeniedException) {
            ExtractResult.Failed(ExtractResult.Reason.BAD_KEY, "This API key isn't allowed to use $MODEL.")
        } catch (e: PaymentRequiredException) {
            ExtractResult.Failed(ExtractResult.Reason.NO_CREDIT, "Your Claude account is out of credit.")
        } catch (e: RateLimitException) {
            ExtractResult.Failed(ExtractResult.Reason.RATE_LIMITED, "Too many requests. Try again in a minute.")
        } catch (e: OverloadedException) {
            ExtractResult.Failed(ExtractResult.Reason.OVERLOADED, "Claude is busy right now. Try again shortly.")
        } catch (e: ContentTooLargeException) {
            ExtractResult.Failed(ExtractResult.Reason.TOO_LARGE, "That's too large to send. Share fewer pages.")
        } catch (e: AnthropicServiceException) {
            // Show the API's own explanation (e.g. "Schema is too complex"): a bare status code can't be acted on.
            val detail = e.apiMessage().orElse(null)?.takeIf { it.isNotBlank() }
            ExtractResult.Failed(ExtractResult.Reason.OTHER, "Claude returned an error (${e.statusCode()})" + (detail?.let { ": $it" } ?: "."))
        } catch (e: AnthropicIoException) {
            ExtractResult.Failed(ExtractResult.Reason.OFFLINE, "No connection. Imports need the internet.")
        }
    }

    private fun schema(): BetaJsonOutputFormat.Schema {
        val b = BetaJsonOutputFormat.Schema.builder()
        ItinerarySchema.schema.forEach { (k, v) -> b.putAdditionalProperty(k, JsonValue.from(v)) }
        return b.build()
    }

    private fun block(f: ImportPart.File): BetaContentBlockParam? {
        val b64 = Base64.getEncoder().encodeToString(f.bytes)
        return when {
            f.mimeType == "application/pdf" -> BetaContentBlockParam.ofDocument(
                BetaRequestDocumentBlock.builder().source(BetaBase64PdfSource.builder().data(b64).build()).title(f.name).build(),
            )
            f.mimeType.startsWith("image/") -> {
                val type = when (f.mimeType) {
                    "image/png" -> BetaBase64ImageSource.MediaType.IMAGE_PNG
                    "image/webp" -> BetaBase64ImageSource.MediaType.IMAGE_WEBP
                    "image/gif" -> BetaBase64ImageSource.MediaType.IMAGE_GIF
                    "image/jpeg" -> BetaBase64ImageSource.MediaType.IMAGE_JPEG
                    else -> return null // never mislabel (e.g. HEIC that couldn't be converted): the API rejects it
                }
                BetaContentBlockParam.ofImage(BetaBase64ImageSource.builder().data(b64).mediaType(type).build())
            }
            f.mimeType.startsWith("text/") -> BetaContentBlockParam.ofDocument(
                BetaRequestDocumentBlock.builder().source(BetaPlainTextSource.builder().data(f.bytes.decodeToString()).build()).title(f.name).build(),
            )
            else -> null
        }
    }

    companion object {
        const val MODEL = "claude-opus-5-5"
        const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
    }
}
