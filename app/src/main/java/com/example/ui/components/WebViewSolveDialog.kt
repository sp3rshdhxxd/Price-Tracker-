package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.remote.FetchedPageContent
import com.example.data.remote.MOBILE_CHROME_USER_AGENT
import com.example.ui.theme.PriceTrackerThemeTokens
import com.example.util.UrlExtractor
import org.json.JSONObject
import org.json.JSONTokener

private const val MAX_LIVE_EXTRACTED_CHARS = 8_000
private const val LIVE_HEAD_CHARS = 5_500
private const val LIVE_TAIL_CHARS = 2_500
private const val INITIAL_SETTLE_DELAY_MS = 900L

/**
 * Full-screen in-app Product Browser & CAPTCHA verification dialog.
 *
 * Strictly monitors genuine product spec/variant changes on Apple India, Amazon India,
 * and Flipkart (ignoring clicks on reviews, cart/bag, sign-in, search, EMI popups,
 * or tracking parameters) and shows an elevated, smoothly animated update pill above
 * the navigation bar when a real spec/variant change is detected.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewSolveDialog(
    url: String,
    title: String?,
    supportsSpecUpdate: Boolean,
    showRetryFooter: Boolean,
    isUpdatingSpec: Boolean,
    browserErrorMessage: String?,
    onOpenInExternalBrowser: (String) -> Unit,
    onUpdateSpecFromLivePage: (FetchedPageContent) -> Unit,
    onRetryExtraction: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = PriceTrackerThemeTokens.extended
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(url) }
    var settledBaselineUrl by remember { mutableStateOf<String?>(null) }
    var settledAppleTotalPrice by remember { mutableStateOf<String?>(null) }
    var lastDismissedChangeKey by remember { mutableStateOf<String?>(null) }
    var detectedChangeKey by remember { mutableStateOf<String?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }

    val showUpdatePill = supportsSpecUpdate &&
        detectedChangeKey != null &&
        detectedChangeKey != lastDismissedChangeKey

    // Subtle border accent pulse when the pill first appears or updates to a new spec.
    val borderGlowAlpha = remember { Animatable(0.45f) }
    LaunchedEffect(showUpdatePill, detectedChangeKey) {
        if (showUpdatePill) {
            borderGlowAlpha.snapTo(0.95f)
            borderGlowAlpha.animateTo(
                targetValue = 0.45f,
                animationSpec = tween(durationMillis = 700),
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.removeJavascriptInterface("PriceTrackerBridge")
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    // Fast SPA history hooks + click-triggered checks + strict Apple configurator total price check.
    val observerScript = remember {
        """
        (function() {
            if (window.__ptObserverInstalled) return;
            window.__ptObserverInstalled = true;
            window.__ptSpecOptionTouched = false;

            function readAppleConfiguredTotal() {
                try {
                    if (window.location.hostname.indexOf('apple.com') === -1) return '';
                    var selectors = [
                        '[data-autom="total-price"]',
                        '[data-autom="summary-price"]',
                        '[data-autom="full-price"]',
                        '[data-autom="bfe-header-price"]',
                        '.rc-prices-fullprice',
                        '.rf-bfe-header-price',
                        '.as-purchaseinfo-price .current_price'
                    ];
                    for (var i = 0; i < selectors.length; i++) {
                        var node = document.querySelector(selectors[i]);
                        if (node && node.innerText && node.innerText.indexOf('₹') !== -1) {
                            return node.innerText.trim().replace(/\s+/g, ' ');
                        }
                    }
                    return '';
                } catch (e) {
                    return '';
                }
            }

            var lastReportedHref = '';
            var lastReportedAppleTotal = '';

            function notifyHost(force) {
                try {
                    var href = window.location.href || '';
                    var appleTotal = readAppleConfiguredTotal();
                    if (force || href !== lastReportedHref || (window.__ptSpecOptionTouched && appleTotal && appleTotal !== lastReportedAppleTotal)) {
                        lastReportedHref = href;
                        lastReportedAppleTotal = appleTotal;
                        if (window.PriceTrackerBridge && window.PriceTrackerBridge.onPageStateChanged) {
                            window.PriceTrackerBridge.onPageStateChanged(href, appleTotal, !!window.__ptSpecOptionTouched);
                        }
                    }
                } catch (e) {}
            }

            // Trigger snappy checks right after a configurator option/radio click so the pill appears quickly.
            document.addEventListener('click', function(ev) {
                try {
                    var el = ev.target;
                    if (!el) return;
                    var tag = (el.tagName || '').toLowerCase();
                    var closestInput = el.closest ? el.closest('input[type="radio"], label, [role="radio"], [data-autom*="option"], [data-autom*="dimension"], .rf-bfe-dimension-base, .form-selector') : null;
                    if (tag === 'input' || closestInput) {
                        window.__ptSpecOptionTouched = true;
                        setTimeout(function() { notifyHost(false); }, 140);
                        setTimeout(function() { notifyHost(false); }, 420);
                    }
                } catch (e) {}
            }, true);

            var origPush = history.pushState;
            if (origPush) {
                history.pushState = function() {
                    var res = origPush.apply(this, arguments);
                    setTimeout(function() { notifyHost(false); }, 90);
                    return res;
                };
            }
            var origReplace = history.replaceState;
            if (origReplace) {
                history.replaceState = function() {
                    var res = origReplace.apply(this, arguments);
                    setTimeout(function() { notifyHost(false); }, 90);
                    return res;
                };
            }
            window.addEventListener('popstate', function() {
                setTimeout(function() { notifyHost(false); }, 120);
            });
            setInterval(function() {
                notifyHost(false);
            }, 550);
            setTimeout(function() { notifyHost(true); }, $INITIAL_SETTLE_DELAY_MS);
        })();
        """.trimIndent()
    }

    val liveExtractScript = remember {
        """
        (function() {
            try {
                var title = document.title || '';
                var rawText = (document.body && document.body.innerText) ? document.body.innerText : '';
                var combined = rawText;
                if (rawText.length > $MAX_LIVE_EXTRACTED_CHARS) {
                    combined = rawText.substring(0, $LIVE_HEAD_CHARS)
                        + "\n--- [SUMMARY / BOTTOM OF PAGE] ---\n"
                        + rawText.substring(rawText.length - $LIVE_TAIL_CHARS);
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
    }

    fun evaluatePageChange(nextUrl: String, appleTotal: String, specOptionTouched: Boolean) {
        if (nextUrl.isBlank() || nextUrl == "about:blank") return
        currentUrl = nextUrl

        val baseline = settledBaselineUrl
        if (baseline == null) {
            if (UrlExtractor.isProductPageUrl(nextUrl)) {
                settledBaselineUrl = nextUrl
                if (appleTotal.isNotBlank()) {
                    settledAppleTotalPrice = appleTotal
                }
            }
            return
        }

        if (settledAppleTotalPrice.isNullOrBlank() && appleTotal.isNotBlank() && !specOptionTouched) {
            settledAppleTotalPrice = appleTotal
        }

        if (!UrlExtractor.isProductPageUrl(nextUrl)) {
            detectedChangeKey = null
            return
        }

        val urlVariantChanged = UrlExtractor.hasProductVariantChanged(baseline, nextUrl)
        val appleTotalChanged = specOptionTouched &&
            UrlExtractor.inferStoreName(nextUrl) == "Apple" &&
            !settledAppleTotalPrice.isNullOrBlank() &&
            appleTotal.isNotBlank() &&
            appleTotal != settledAppleTotalPrice

        if (urlVariantChanged || appleTotalChanged) {
            detectedChangeKey = "${UrlExtractor.canonicalProductSignature(nextUrl)}::$appleTotal"
        } else {
            detectedChangeKey = null
        }
    }

    fun triggerLiveExtractionAndUpdate() {
        val wv = webViewRef ?: return
        CookieManager.getInstance().flush()
        wv.evaluateJavascript(liveExtractScript) { rawJson ->
            val page = decodeLiveWebViewPayload(rawJson, currentUrl)
            onUpdateSpecFromLivePage(page)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.browser_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    IconButton(
                        onClick = { onOpenInExternalBrowser(currentUrl) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("browser_open_external_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.browser_open_external),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_webview_dialog_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.webview_dialog_close),
                        )
                    }
                }

                if (isPageLoading && loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // WebView + Elevated Floating Spec-Change Update Pill Overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewRef = this
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    userAgentString = MOBILE_CHROME_USER_AGENT
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                }

                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onPageStateChanged(
                                            href: String?,
                                            appleTotal: String?,
                                            specOptionTouched: Boolean,
                                        ) {
                                            mainHandler.post {
                                                evaluatePageChange(
                                                    nextUrl = href.orEmpty(),
                                                    appleTotal = appleTotal.orEmpty(),
                                                    specOptionTouched = specOptionTouched,
                                                )
                                            }
                                        }
                                    },
                                    "PriceTrackerBridge",
                                )

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                        isPageLoading = newProgress < 100
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                        return scheme != "http" && scheme != "https"
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView?,
                                        updatedUrl: String?,
                                        isReload: Boolean,
                                    ) {
                                        super.doUpdateVisitedHistory(view, updatedUrl, isReload)
                                        if (!updatedUrl.isNullOrBlank() && updatedUrl != "about:blank") {
                                            mainHandler.post {
                                                evaluatePageChange(
                                                    nextUrl = updatedUrl,
                                                    appleTotal = "",
                                                    specOptionTouched = false,
                                                )
                                            }
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                        super.onPageFinished(view, finishedUrl)
                                        isPageLoading = false
                                        if (!finishedUrl.isNullOrBlank() && finishedUrl != "about:blank") {
                                            currentUrl = finishedUrl
                                            evaluatePageChange(
                                                nextUrl = finishedUrl,
                                                appleTotal = "",
                                                specOptionTouched = false,
                                            )
                                            view?.evaluateJavascript(observerScript, null)
                                        }
                                    }
                                }

                                loadUrl(url)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Elevated Floating Pill — comfortably above the bottom edge & gesture bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = !browserErrorMessage.isNullOrBlank(),
                            enter = fadeIn(tween(200)) + slideInVertically { it / 2 },
                            exit = fadeOut(tween(180)) + slideOutVertically { it / 2 },
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                                shadowElevation = 6.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = browserErrorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showUpdatePill || isUpdatingSpec,
                            enter = fadeIn(animationSpec = tween(durationMillis = 240)) +
                                slideInVertically(
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    initialOffsetY = { it / 2 },
                                ) +
                                scaleIn(
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    initialScale = 0.94f,
                                ),
                            exit = fadeOut(animationSpec = tween(durationMillis = 180)) +
                                slideOutVertically(
                                    animationSpec = tween(durationMillis = 180),
                                    targetOffsetY = { it / 2 },
                                ) +
                                scaleOut(
                                    animationSpec = tween(durationMillis = 180),
                                    targetScale = 0.95f,
                                ),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = extended.heroStart,
                                shadowElevation = 12.dp,
                                border = BorderStroke(
                                    width = 1.25.dp,
                                    color = extended.heroGlow.copy(alpha = borderGlowAlpha.value),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("browser_update_spec_pill"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = extended.heroGlow,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = if (isUpdatingSpec) {
                                            stringResource(R.string.browser_updating_label)
                                        } else {
                                            stringResource(R.string.browser_update_pill_prompt)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = extended.heroOnPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Button(
                                        onClick = { triggerLiveExtractionAndUpdate() },
                                        enabled = !isUpdatingSpec,
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extended.heroGlow,
                                            contentColor = extended.heroStart,
                                        ),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .testTag("browser_confirm_update_spec_button"),
                                    ) {
                                        if (isUpdatingSpec) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = extended.heroStart,
                                            )
                                        } else {
                                            Text(
                                                text = stringResource(R.string.browser_update_pill_action),
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }

                                    if (!isUpdatingSpec) {
                                        IconButton(
                                            onClick = { lastDismissedChangeKey = detectedChangeKey },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("browser_dismiss_update_pill_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.browser_dismiss_pill),
                                                tint = extended.heroOnSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional bottom CAPTCHA / Re-check footer when opened for an error or pending add
                if (showRetryFooter) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = {
                                CookieManager.getInstance().flush()
                                onRetryExtraction()
                            },
                            enabled = !isUpdatingSpec,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("webview_retry_extraction_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.webview_dialog_retry),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun decodeLiveWebViewPayload(rawResult: String?, fallbackUrl: String): FetchedPageContent {
    if (rawResult.isNullOrBlank() || rawResult == "null") {
        return FetchedPageContent(finalUrl = fallbackUrl, title = "", bodyText = "")
    }
    val unwrapped = runCatching {
        when (val token = JSONTokener(rawResult).nextValue()) {
            is String -> token
            is JSONObject -> token.toString()
            else -> rawResult
        }
    }.getOrDefault(rawResult)

    val json = runCatching { JSONObject(unwrapped) }.getOrNull()
        ?: return FetchedPageContent(finalUrl = fallbackUrl, title = "", bodyText = "")

    return FetchedPageContent(
        finalUrl = sanitizeBrowserText(json.optString("finalUrl").ifBlank { fallbackUrl }),
        title = sanitizeBrowserText(json.optString("title")),
        bodyText = sanitizeBrowserText(json.optString("text")),
    )
}

private fun sanitizeBrowserText(input: String): String {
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
            Character.isLowSurrogate(ch) -> Unit
            ch == '\n' || ch == '\t' || ch >= ' ' -> sb.append(ch)
        }
        i++
    }
    return sb.toString()
        .replace(Regex("[ \\t]{2,}"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}
