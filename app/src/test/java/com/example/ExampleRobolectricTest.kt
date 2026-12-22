package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.IndianCurrencyFormatter
import com.example.util.UrlExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Price Tracker", appName)
    }

    @Test
    fun `extracts first url from Amazon and Flipkart share text`() {
        val amazonShare = "Check out this deal! https://amzn.in/d/9xYzAbC."
        assertEquals("https://amzn.in/d/9xYzAbC", UrlExtractor.extractFirstUrl(amazonShare))
        assertEquals("Amazon", UrlExtractor.inferStoreName("https://amzn.in/d/9xYzAbC"))

        val flipkartShare = "Take a look at this on Flipkart https://dl.flipkart.com/s/abc123NNN"
        assertEquals("https://dl.flipkart.com/s/abc123NNN", UrlExtractor.extractFirstUrl(flipkartShare))
        assertEquals("Flipkart", UrlExtractor.inferStoreName("https://dl.flipkart.com/s/abc123NNN"))

        val appleUrl = "https://www.apple.com/in/shop/buy-iphone/iphone-16-pro"
        assertEquals("Apple", UrlExtractor.inferStoreName(appleUrl))
        assertNull(UrlExtractor.extractFirstUrl("No link here at all"))
    }

    @Test
    fun `formats INR in Indian numbering system without trailing zero decimals`() {
        assertEquals("₹1,24,900", IndianCurrencyFormatter.formatInr(124900.0))
        assertEquals("₹1,249.50", IndianCurrencyFormatter.formatInr(1249.5))
        assertEquals("+₹14,500", IndianCurrencyFormatter.formatSignedDelta(14500.0))
        assertEquals("-₹2,400", IndianCurrencyFormatter.formatSignedDelta(-2400.0))
        assertEquals("+9.2%", IndianCurrencyFormatter.formatSignedPercent(9.24))
    }
}
