package com.example.data.remote

import android.util.Log
import com.example.util.UrlExtractor
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiPriceExtractor"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ExtractedProductInfo(
    val productName: String,
    val storeName: String,
    val priceInr: Double,
    val inStock: Boolean,
    val errorReason: String?,
)

class PriceExtractionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Extracts structured Indian e-commerce product details from WebView page text using
 * Firebase AI Logic (Gemini 4 Hydrogen primary with Gemini 3.5 Flash-Lite failover).
 */
class GeminiPriceExtractor {

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "productName" to Schema.string(
                description = "Clean, concise product title (brand + model + key variant like chip/memory/storage, max 85 chars)."
            ),
            "storeName" to Schema.enumeration(
                values = listOf("Amazon", "Flipkart", "Apple", "Other"),
                description = "Normalized store name."
            ),
            "priceInr" to Schema.double(
                description = "Actual outright selling price in INR as a positive number. Return 0 if out of stock with no selling price, CAPTCHA/robot check, login wall, or no valid selling price found."
            ),
            "inStock" to Schema.boolean(
                description = "true if currently available to buy, false if out of stock, currently unavailable, or page blocked."
            ),
            "errorReason" to Schema.string(
                description = "Short explanation if CAPTCHA/blocked, login wall, out of stock, or price missing; empty string when extraction succeeds."
            ),
        ),
        optionalProperties = listOf("errorReason")
    )

    private val systemPrompt = content {
        text(
            """
            You extract product pricing from Indian e-commerce webpages (Amazon India, Flipkart, Apple India, or other Indian stores).
            Follow these rules strictly:
            1. priceInr MUST be ONLY the actual outright selling price in Indian Rupees (INR).
            2. STRICTLY IGNORE:
               - Monthly EMI prices (e.g., "₹4,500/mo", "No Cost EMI from ₹...", "EMI starts at ...")
               - Exchange / trade-in discounted prices (e.g., "Up to ₹25,000 off on exchange", "With exchange", "Trade-in credit")
               - Bank card, UPI, cashback, or coupon instant-discount prices
               - Strikethrough M.R.P. / list price when a lower active selling price is displayed
               - Delivery charges, protection plans, AppleCare+, or accessory add-on prices
            3. On Apple India pages (including Mac/iPhone configurator pages), prefer the total configured outright purchase price in INR (e.g., "₹2,49,900.00" or "Total ₹..."), NOT the monthly EMI installment or individual upgrade add-on deltas ("+₹20,000.00").
            4. If the page shows a CAPTCHA / robot check ("Enter the characters you see below", "Sorry, we just need to make sure you're not a robot"), a login wall, or an error page, set priceInr = 0, inStock = false, and provide a short errorReason (e.g., "Store requested CAPTCHA check").
            5. If the product is "Currently unavailable", "Out of Stock", or "Sold Out" and has no active outright selling price, set priceInr = 0, inStock = false, and errorReason = "Currently out of stock".
            6. productName should be clean and readable without SEO spam, store suffix ("- Amazon.in", "| Flipkart.com"), or promotional phrases.
            7. storeName MUST be one of: "Amazon", "Flipkart", "Apple", or "Other".
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = extractionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt,
        )

    private val primaryModel by lazy {
        createModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    suspend fun extractProductInfo(page: FetchedPageContent): ExtractedProductInfo {
        val prompt = buildString {
            appendLine("Final URL: ${page.finalUrl}")
            appendLine("Page Title: ${page.title}")
            appendLine()
            appendLine("Visible Page Text:")
            append(page.bodyText)
        }

        val jsonString = try {
            runWithFallback(prompt)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini extraction timed out after fallback attempt", e)
            throw PriceExtractionException("AI price extraction timed out. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini price extraction failed", e)
            throw PriceExtractionException(buildReadableErrorMessage(e), e)
        }

        if (jsonString.isBlank()) {
            throw PriceExtractionException("AI returned an empty response.")
        }

        return try {
            val json = JSONObject(jsonString)
            val rawName = json.optString("productName").trim()
            val cleanName = rawName.ifBlank {
                page.title
                    .replace(" : Amazon.in", "", ignoreCase = true)
                    .replace(" - Amazon.in", "", ignoreCase = true)
                    .replace(" | Flipkart.com", "", ignoreCase = true)
                    .replace(" - Apple (IN)", "", ignoreCase = true)
                    .trim()
                    .ifBlank { "Tracked Product" }
            }
            val storeName = UrlExtractor.normalizeStoreName(
                rawStore = json.optString("storeName"),
                url = page.finalUrl
            )
            val priceInr = json.optDouble("priceInr", 0.0).let {
                if (it.isFinite() && it > 0.0) it else 0.0
            }
            val inStock = json.optBoolean("inStock", priceInr > 0.0)
            val errorReason = json.optString("errorReason").trim().ifBlank { null }

            ExtractedProductInfo(
                productName = cleanName,
                storeName = storeName,
                priceInr = priceInr,
                inStock = inStock,
                errorReason = errorReason,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse structured Gemini JSON: $jsonString", e)
            throw PriceExtractionException("Could not parse extracted product details.", e)
        }
    }

    private fun collectErrorChainText(e: Throwable): String =
        generateSequence(e) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" | ")
            .lowercase()

    private fun isNonTransientFailure(e: Throwable): Boolean {
        val chainText = collectErrorChainText(e)
        return "app check" in chainText ||
            "api key" in chainText ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(chainText)
    }

    private fun isTransientOrRecoverableAiFailure(e: Exception): Boolean {
        if (isNonTransientFailure(e)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException || e is UnknownException) {
            return true
        }
        if (e is ServerException) {
            val message = collectErrorChainText(e)
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamModel(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        return buffer.toString()
    }

    private suspend fun runWithFallback(prompt: String): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { streamModel(primaryModel, prompt) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientOrRecoverableAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model failed (${buildReadableErrorMessage(e)}); falling back", e)
        }

        // Fallback attempt: try streaming on gemini-3.5-flash-lite, and if streaming itself throws
        // an SDK UnknownException (e.g., SSE decode hiccup), retry once with unary generateContent.
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            try {
                streamModel(fallbackModel, prompt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnknownException) {
                if (isNonTransientFailure(e)) throw e
                Log.w(TAG, "Fallback stream hit UnknownException; retrying unary generateContent", e)
                fallbackModel.generateContent(prompt).text.orEmpty()
            }
        }
    }

    private fun buildReadableErrorMessage(e: Throwable): String {
        val messages = generateSequence(e) { it.cause }
            .mapNotNull { t ->
                t.message?.trim()?.takeIf { it.isNotBlank() }
            }
            .toList()

        val specific = messages.firstOrNull {
            !it.equals("Something unexpected happened.", ignoreCase = true)
        }
        return when {
            specific != null -> specific
            e.cause != null -> "AI request failed (${e.cause!!.javaClass.simpleName}). Please try again."
            else -> e.localizedMessage ?: "AI extraction failed. Please try again."
        }
    }
}
