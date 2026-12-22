package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "HiddenWebViewFetcher"
private const val POST_LOAD_RENDER_DELAY_MS = 2_500L
private const val HYDRATION_RETRY_DELAY_MS = 2_500L
private const val PAGE_LOAD_TIMEOUT_MS = 32_000L
private const val MAX_EXTRACTED_CHARS = 8_000
private const val HEAD_CHARS = 5_500
private const val TAIL_CHARS = 2_500

const val MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"

data class FetchedPageContent(
    val finalUrl: String,
    val title: String,
    val bodyText: String,
)

class WebViewFetchException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Loads e-commerce product URLs in an offscreen Android WebView on the main thread.
 * Serialized with a Mutex so refreshes always execute one item at a time sequentially.
 */
class HiddenWebViewFetcher(context: Context) {
    private val appContext = context.applicationContext
    private val fetchMutex = Mutex()

    suspend fun fetchPageContent(url: String): FetchedPageContent = fetchMutex.withLock {
        try {
            withTimeout(PAGE_LOAD_TIMEOUT_MS) {
                loadAndExtractOnMain(url)
            }
        } catch (e: TimeoutCancellationException) {
            throw WebViewFetchException("Page load timed out. The store may be slow or blocking access.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: WebViewFetchException) {
            throw e
        } catch (e: Exception) {
            throw WebViewFetchException(e.localizedMessage ?: "Failed to load store page.", e)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun loadAndExtractOnMain(targetUrl: String): FetchedPageContent =
        withContext(Dispatchers.Main) {
            val mainHandler = Handler(Looper.getMainLooper())
            var pendingExtraction: Runnable? = null
            var webView: WebView? = null

            try {
                suspendCancellableCoroutine { continuation ->
                    val wv = WebView(appContext)
                    webView = wv

                    // Provide realistic mobile viewport bounds and active timers so SPA configurators hydrate.
                    wv.layout(0, 0, 1080, 1920)
                    wv.onResume()
                    wv.resumeTimers()

                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

                    wv.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        userAgentString = MOBILE_CHROME_USER_AGENT
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    }

                    var finished = false
                    var latestUrl = targetUrl

                    fun completeSuccess(result: FetchedPageContent) {
                        if (!finished && continuation.isActive) {
                            finished = true
                            pendingExtraction?.let { mainHandler.removeCallbacks(it) }
                            continuation.resume(result)
                        }
                    }

                    fun completeFailure(error: WebViewFetchException) {
                        if (!finished && continuation.isActive) {
                            finished = true
                            pendingExtraction?.let { mainHandler.removeCallbacks(it) }
                            continuation.resumeWithException(error)
                        }
                    }

                    // Captures document title + up to 8,000 chars of visible innerText.
                    // For long configurator pages (e.g., Apple India MacBook/iPhone), preserves both
                    // the top header/options AND the bottom sticky total price bar.
                    val extractScript = """
                        (function() {
                            try {
                                var title = document.title || '';
                                var rawText = (document.body && document.body.innerText) ? document.body.innerText : '';
                                var combined = rawText;
                                if (rawText.length > $MAX_EXTRACTED_CHARS) {
                                    combined = rawText.substring(0, $HEAD_CHARS)
                                        + "\n--- [SUMMARY / BOTTOM OF PAGE] ---\n"
                                        + rawText.substring(rawText.length - $TAIL_CHARS);
                                }
                                return JSON.stringify({
                                    title: title,
                                    text: combined,
                                    finalUrl: window.location.href || ''
                                });
                            } catch (e) {
                                return JSON.stringify({ title: '', text: '', finalUrl: window.location.href || '' });
                            }
                        })();
                    """.trimIndent()

                    fun runExtraction(view: WebView?, allowHydrationRetry: Boolean) {
                        if (finished || !continuation.isActive) return
                        view?.evaluateJavascript(extractScript) { rawJson ->
                            if (finished || !continuation.isActive) return@evaluateJavascript
                            try {
                                val parsed = decodeJsResult(rawJson, latestUrl)
                                val hasCurrencySignal = parsed.bodyText.contains('₹') ||
                                    parsed.bodyText.contains("INR", ignoreCase = true) ||
                                    parsed.bodyText.contains("Rs.", ignoreCase = true) ||
                                    parsed.bodyText.contains("MRP", ignoreCase = true)

                                // Give heavy React/Apple SPAs one extra window if price hasn't hydrated yet.
                                if (allowHydrationRetry && (!hasCurrencySignal || parsed.bodyText.length < 250)) {
                                    Log.d(TAG, "Price text not hydrated yet (${parsed.bodyText.length} chars); retrying after ${HYDRATION_RETRY_DELAY_MS}ms")
                                    val retryTask = Runnable {
                                        runExtraction(view, allowHydrationRetry = false)
                                    }
                                    pendingExtraction = retryTask
                                    mainHandler.postDelayed(retryTask, HYDRATION_RETRY_DELAY_MS)
                                    return@evaluateJavascript
                                }

                                if (parsed.bodyText.isBlank() && parsed.title.isBlank()) {
                                    completeFailure(
                                        WebViewFetchException("Store page returned empty content.")
                                    )
                                } else {
                                    completeSuccess(parsed)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to parse WebView JS extraction", e)
                                completeFailure(
                                    WebViewFetchException("Could not read product page text.", e)
                                )
                            }
                        }
                    }

                    wv.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val nextUrl = request?.url?.toString().orEmpty()
                            val scheme = request?.url?.scheme?.lowercase().orEmpty()
                            return if (scheme == "http" || scheme == "https") {
                                latestUrl = nextUrl
                                false // Follow HTTP/HTTPS redirects inside the hidden WebView.
                            } else {
                                // Block app-link intents (amzn://, flipkart://, intent://) from leaving WebView.
                                Log.d(TAG, "Blocked non-HTTP redirect scheme: $scheme")
                                true
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (finished || url.isNullOrBlank() || url == "about:blank") return
                            latestUrl = url

                            // Debounce across chained short-link redirects and wait 2.5s for dynamic JS pricing.
                            pendingExtraction?.let { mainHandler.removeCallbacks(it) }
                            val extractionTask = Runnable {
                                runExtraction(view, allowHydrationRetry = true)
                            }
                            pendingExtraction = extractionTask
                            mainHandler.postDelayed(extractionTask, POST_LOAD_RENDER_DELAY_MS)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                val description = error?.description?.toString().orEmpty()
                                Log.w(TAG, "Main frame WebView error: $description")
                                completeFailure(
                                    WebViewFetchException(
                                        if (description.isNotBlank()) "Network error: $description"
                                        else "Unable to reach store page."
                                    )
                                )
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?
                        ) {
                            handler?.cancel()
                            completeFailure(WebViewFetchException("Secure connection failed for store page."))
                        }
                    }

                    continuation.invokeOnCancellation {
                        finished = true
                        pendingExtraction?.let { mainHandler.removeCallbacks(it) }
                    }

                    wv.loadUrl(targetUrl)
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    pendingExtraction?.let { mainHandler.removeCallbacks(it) }
                    webView?.let { wv ->
                        runCatching {
                            wv.stopLoading()
                            wv.webViewClient = WebViewClient()
                            wv.loadUrl("about:blank")
                            wv.clearHistory()
                            wv.destroy()
                        }
                    }
                }
            }
        }

    private fun decodeJsResult(rawResult: String?, fallbackUrl: String): FetchedPageContent {
        if (rawResult.isNullOrBlank() || rawResult == "null") {
            return FetchedPageContent(finalUrl = fallbackUrl, title = "", bodyText = "")
        }
        val unwrapped = when (val token = JSONTokener(rawResult).nextValue()) {
            is String -> token
            is JSONObject -> token.toString()
            else -> rawResult
        }
        val json = JSONObject(unwrapped)
        val finalUrl = sanitizeText(json.optString("finalUrl").ifBlank { fallbackUrl })
        val title = sanitizeText(json.optString("title"))
        val bodyText = sanitizeText(json.optString("text"))
        return FetchedPageContent(
            finalUrl = finalUrl,
            title = title,
            bodyText = bodyText,
        )
    }

    /**
     * Strips lone UTF-16 surrogates, null bytes, and invisible control characters from scraped DOM text
     * so JSON payloads sent to Gemini are always well-formed.
     */
    private fun sanitizeText(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                Character.isHighSurrogate(ch) -> {
                    if (i + 1 < input.length && Character.isLowSurrogate(input[i + 1])) {
                        sb.append(ch).append(input[i + 1])
                        i += 2
                        continue
                    }
                }
                Character.isLowSurrogate(ch) -> {
                    // Drop unpaired low surrogate.
                }
                ch == '\n' || ch == '\t' || ch >= ' ' -> {
                    sb.append(ch)
                }
            }
            i++
        }
        return sb.toString()
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
