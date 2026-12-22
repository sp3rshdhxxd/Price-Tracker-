package com.example.util

import java.net.URI

object UrlExtractor {
    private val URL_REGEX = Regex(
        pattern = """https?://[^\s"'<>()\[\]{}]+""",
        option = RegexOption.IGNORE_CASE
    )

    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', '!', '?', ';', ':', ')', ']', '}', '"', '\'')

    private val AMAZON_ASIN_REGEX = Regex("""/(?:dp|gp/product)/([A-Z0-9]{10})(?:/|$|\?)""", RegexOption.IGNORE_CASE)
    private val FLIPKART_ITM_REGEX = Regex("""/p/(itm[a-z0-9]+)""", RegexOption.IGNORE_CASE)

    private val NON_PRODUCT_PATH_SEGMENTS = listOf(
        "/cart", "/viewcart", "/bag", "/checkout", "/signin", "/login", "/ap/",
        "/account", "/orders", "/wishlist", "/favorites", "/help", "/support",
        "/customer-service", "/product-reviews", "/reviews", "/gp/aw/cr/",
        "/offer-listing", "/privacy", "/terms", "/legal", "/trade-in",
        "/search", "/s", "/hz/", "/gp/css/"
    )

    private val IGNORED_QUERY_PARAMS = setOf(
        "ref", "ref_", "pf_rd_r", "pf_rd_p", "pf_rd_m", "pf_rd_s", "pf_rd_t", "pf_rd_i",
        "pd_rd_r", "pd_rd_w", "pd_rd_wg", "pd_rd_i", "qid", "sr", "keywords", "dib", "dib_tag",
        "sp_csd", "psc", "th", "content-id", "crid", "sprefix", "ufe", "tag", "linkcode",
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "otracker", "otracker1", "fm", "iid", "ppt", "ppn", "ssid", "qh", "srno", "marketplace",
        "store", "sattr", "st", "cmpid", "affid", "fbclid", "gclid", "lid", "page", "sort"
    )

    /**
     * Extracts the first http:// or https:// URL from shared or pasted text.
     * Handles extra prose prepended by Amazon/Flipkart mobile share intents.
     */
    fun extractFirstUrl(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        val match = URL_REGEX.find(rawInput.trim()) ?: return null
        val cleaned = match.value.trimEnd(*TRAILING_PUNCTUATION)
        return cleaned.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
    }

    /**
     * Infers a normalized store badge name from a URL host.
     */
    fun inferStoreName(url: String): String {
        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        return when {
            host.contains("amazon.") || host.contains("amzn.") -> "Amazon"
            host.contains("flipkart.") || host.contains("fkrt.") -> "Flipkart"
            host.contains("apple.com") -> "Apple"
            else -> "Other"
        }
    }

    fun normalizeStoreName(rawStore: String?, url: String): String {
        val candidate = rawStore.orEmpty().trim().lowercase()
        return when {
            candidate == "amazon" || candidate.contains("amazon") -> "Amazon"
            candidate == "flipkart" || candidate.contains("flipkart") -> "Flipkart"
            candidate == "apple" || candidate.contains("apple") -> "Apple"
            else -> inferStoreName(url)
        }
    }

    /**
     * Strictly verifies whether a URL points to an actual product/configurator page rather than
     * reviews, cart/bag, sign-in, search results, support, or home pages.
     */
    fun isProductPageUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return false

        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        val path = (uri.rawPath ?: "").lowercase().trimEnd('/')
        val params = parseQueryParams(uri.rawQuery)

        // Exclude known non-product paths across all stores.
        if (path.isBlank() || NON_PRODUCT_PATH_SEGMENTS.any { seg ->
                path == seg || path.startsWith("$seg/") || path.contains("$seg/")
            }
        ) {
            return false
        }

        return when {
            host.contains("amazon.") -> {
                AMAZON_ASIN_REGEX.containsMatchIn(path)
            }
            host.contains("flipkart.") -> {
                val hasPid = !params["pid"].isNullOrBlank()
                val hasItm = FLIPKART_ITM_REGEX.containsMatchIn(path)
                hasPid || hasItm
            }
            host.contains("apple.com") -> {
                path.contains("/shop/xc/product/") ||
                    path.contains("/shop/buy-") ||
                    path.contains("/shop/product/")
            }
            else -> {
                // Generic store: require a non-root path that did not match excluded segments.
                path.count { it == '/' } >= 1
            }
        }
    }

    /**
     * Produces a canonical product/variant signature for Apple India, Amazon India, Flipkart,
     * and generic store URLs so spec/variant changes (RAM, storage, color, ASIN, PID) are
     * reliably detected while ignoring analytics/tracking query noise and param ordering.
     */
    fun canonicalProductSignature(url: String): String {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return url.trim()
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        val path = (uri.rawPath ?: "").trimEnd('/')
        val params = parseQueryParams(uri.rawQuery)

        return when {
            // Amazon India: ASIN in /dp/<ASIN> or /gp/product/<ASIN> uniquely identifies the variant.
            host.contains("amazon.") -> {
                val asin = AMAZON_ASIN_REGEX.find(path)?.groupValues?.getOrNull(1)?.uppercase()
                if (asin != null) "amazon:$asin" else "amazon:$path"
            }

            // Flipkart: `pid` query param (or `/p/itm...` fallback) uniquely identifies the variant SKU.
            host.contains("flipkart.") -> {
                val pid = params["pid"]?.uppercase()
                val itm = FLIPKART_ITM_REGEX.find(path)?.groupValues?.getOrNull(1)?.lowercase()
                when {
                    !pid.isNullOrBlank() -> "flipkart:pid=$pid"
                    !itm.isNullOrBlank() -> "flipkart:itm=$itm"
                    else -> "flipkart:$path"
                }
            }

            // Apple India: path + sorted option.* / product params capture exact Mac/iPhone/iPad specs.
            host.contains("apple.com") -> {
                val significant = params.filterKeys { key ->
                    val lower = key.lowercase()
                    lower.startsWith("option.") || lower == "product"
                }.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
                "apple:${path.lowercase()}?$significant"
            }

            // Other stores: host + path + sorted non-tracking query parameters.
            else -> {
                val significant = params.filterKeys { it.lowercase() !in IGNORED_QUERY_PARAMS }
                    .toSortedMap()
                    .entries
                    .joinToString("&") { "${it.key}=${it.value}" }
                "$host:${path.lowercase()}?$significant"
            }
        }
    }

    /**
     * Returns true ONLY when the user navigated to a genuine product/variant page on the same store
     * whose canonical spec/variant signature differs from the settled baseline product URL.
     * Prevents false triggers when clicking reviews, cart, sign-in, search, FAQs, or tracking links.
     */
    fun hasProductVariantChanged(baselineUrl: String, currentUrl: String): Boolean {
        if (baselineUrl.isBlank() || currentUrl.isBlank()) return false
        if (!isProductPageUrl(currentUrl)) return false

        // Stay within the same store family so clicking an external link/ad/support site never triggers.
        val baselineStore = inferStoreName(baselineUrl)
        val currentStore = inferStoreName(currentUrl)
        if (baselineStore != currentStore) return false
        if (baselineStore == "Other") {
            val baseHost = runCatching { URI(baselineUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull()
            val curHost = runCatching { URI(currentUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull()
            if (baseHost != curHost) return false
        }

        return canonicalProductSignature(baselineUrl) != canonicalProductSignature(currentUrl)
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = pair.substring(0, idx)
                val value = pair.substring(idx + 1)
                result[key] = value
            } else {
                result[pair] = ""
            }
        }
        return result
    }
}
