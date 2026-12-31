package com.moez.QKSMS.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlCleanerTest {

    @Test
    fun `strips utm parameters and keeps the rest`() {
        assertEquals(
                "https://example.com/x?id=5",
                UrlCleaner.clean("https://example.com/x?utm_source=a&id=5&utm_medium=b"))
    }

    @Test
    fun `strips fbclid and gclid`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?fbclid=abc&page=2&gclid=xyz"))
    }

    @Test
    fun `strips dclid and msclkid`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?dclid=xyz&page=2&msclkid=abc"))
    }

    @Test
    fun `strips mc_eid and mc_cid`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?mc_eid=a&page=2&mc_cid=b"))
    }

    @Test
    fun `strips yclid igshid and twclid`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?yclid=a&igshid=b&twclid=c&page=2"))
    }

    @Test
    fun `strips ref ref_src and ref_url`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?ref=src&ref_src=1&ref_url=x&page=2"))
    }

    @Test
    fun `strips hsenc hsmi vero_id oly_anon_id and wickedid`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?_hsenc=a&_hsmi=b&vero_id=c&oly_anon_id=d&wickedid=e&page=2"))
    }

    @Test
    fun `strips mkt_tok and spotify si`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?mkt_tok=a&si=b&page=2"))
    }

    @Test
    fun `strips gbraid and wbraid`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?gbraid=a&wbraid=b&page=2"))
    }

    @Test
    fun `strips ga and gl client ids`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?_ga=1&_gl=1c2&page=2"))
    }

    @Test
    fun `strips ad campaign ids`() {
        assertEquals(
                "https://example.com/p?page=2",
                UrlCleaner.clean("https://example.com/p?cmpid=a&campaign_id=b&ad_id=c&adset_id=d&adgroup_id=e&page=2"))
    }

    @Test
    fun `keeps functionally required parameters`() {
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s&list=PL123&si=track"
        assertEquals(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s&list=PL123",
                UrlCleaner.clean(url))
    }

    @Test
    fun `keeps repeated parameters in order`() {
        assertEquals(
                "https://example.com/s?tag=a&tag=b&tag=c",
                UrlCleaner.clean("https://example.com/s?tag=a&tag=b&utm_source=x&tag=c"))
    }

    @Test
    fun `returns the base url when every parameter is tracking`() {
        assertEquals(
                "https://example.com/article",
                UrlCleaner.clean("https://example.com/article?utm_source=a&fbclid=b&mc_eid=c"))
    }

    @Test
    fun `preserves the fragment`() {
        assertEquals(
                "https://example.com/doc?page=3#section-2",
                UrlCleaner.clean("https://example.com/doc?utm_campaign=z&page=3#section-2"))
    }

    @Test
    fun `leaves urls without a query untouched`() {
        val url = "https://example.com/path"
        assertEquals(url, UrlCleaner.clean(url))
    }

    @Test
    fun `leaves non-http schemes untouched`() {
        assertEquals("mailto:someone@example.com?subject=hi", UrlCleaner.clean("mailto:someone@example.com?subject=hi"))
        assertEquals("tel:+15551234", UrlCleaner.clean("tel:+15551234"))
        assertEquals("content://sms/1?utm_source=x", UrlCleaner.clean("content://sms/1?utm_source=x"))
    }

    @Test
    fun `leaves malformed input untouched`() {
        assertEquals("not a url", UrlCleaner.clean("not a url"))
        assertEquals("", UrlCleaner.clean(""))
    }

    @Test
    fun `cleans links written without a scheme`() {
        assertEquals("www.example.com/a?id=1", UrlCleaner.clean("www.example.com/a?utm_source=x&id=1"))
        assertEquals("example.com/a", UrlCleaner.clean("example.com/a?utm_source=x"))
        assertEquals("example.com/go?to=https://a.example/b", UrlCleaner.clean("example.com/go?to=https://a.example/b&fbclid=1"))
        assertEquals("mailto:a@example.com?utm_source=x", UrlCleaner.clean("mailto:a@example.com?utm_source=x"))
    }

    @Test
    fun `cleans every link in a message and keeps the rest`() {
        assertEquals("Sale (https://example.com/sale?id=42)! Or www.example.org/x, ok?\nBye",
                UrlCleaner.cleanText("Sale (https://example.com/sale?utm_source=sms&id=42)! Or www.example.org/x?gclid=1, ok?\nBye"))
    }

    @Test
    fun `a link is never removed, even when every parameter is tracking`() {
        assertEquals("See https://example.com/.", UrlCleaner.cleanText("See https://example.com/?utm_source=a&fbclid=b."))
        assertEquals("https://1.2.3.4/p#top", UrlCleaner.cleanText("https://1.2.3.4/p?si=a#top"))
    }

    @Test
    fun `text without trackers is unchanged`() {
        listOf("", "Really? source=me", "mail a@example.com?ref=1", "https://example.com/a?id=1&page=2", "https://example.com/a", "Hi.there?ok")
                .forEach { assertEquals(it, UrlCleaner.cleanText(it)) }
    }

    @Test
    fun `the self test shows four working links`() {
        assertEquals("P-SMS tracker test:\nhttps://example.com/sale?id=42\nhttps://shop.example.org/item?color=red\n"
                + "https://news.example.net/story?page=2\nhttps://video.example.com/watch?v=abc123", UrlCleaner.cleanText(UrlCleaner.TEST_MESSAGE))
        assertEquals(listOf("utm_source", "utm_medium", "utm_campaign", "fbclid", "gclid", "mc_eid", "si"),
                UrlCleaner.trackersIn(UrlCleaner.TEST_MESSAGE))
    }

    @Test
    fun `does not decode or re-encode values`() {
        assertEquals(
                "https://example.com/s?q=a%20b%2Fc",
                UrlCleaner.clean("https://example.com/s?q=a%20b%2Fc&utm_source=news"))
    }

    @Test
    fun `matches parameter names case insensitively`() {
        assertEquals(
                "https://example.com/x?ID=5",
                UrlCleaner.clean("https://example.com/x?UTM_Source=a&ID=5"))
    }

    @Test
    fun `handles scheme in upper case`() {
        assertEquals(
                "HTTPS://example.com/x?id=5",
                UrlCleaner.clean("HTTPS://example.com/x?utm_source=a&id=5"))
    }

    @Test
    fun `isTracking matches exact names but not prefixes of other names`() {
        assertTrue(UrlCleaner.isTracking("si"))
        assertTrue(UrlCleaner.isTracking("ref"))
        assertTrue(UrlCleaner.isTracking("utm_source"))
        assertTrue(UrlCleaner.isTracking("twclid"))
        assertTrue(UrlCleaner.isTracking("_hsenc"))

        assertFalse(UrlCleaner.isTracking("sitemap"))
        assertFalse(UrlCleaner.isTracking("refresh"))
        assertFalse(UrlCleaner.isTracking("id"))
        assertFalse(UrlCleaner.isTracking("v"))
    }

    @Test
    fun `keep list covers the plan's functionally required params`() {
        // Amazon needs node and asin to resolve the product; ref is just a referrer tag.
        assertEquals(
                "https://www.amazon.com/dp/B000000000?node=123&asin=B000000000",
                UrlCleaner.clean("https://www.amazon.com/dp/B000000000?node=123&asin=B000000000&ref=sp"))
        // Maps needs q and ll to resolve the pin; utm_source is pure tracking.
        assertEquals(
                "https://maps.google.com/?q=12.34,-56.78&ll=12.34,-56.78",
                UrlCleaner.clean("https://maps.google.com/?q=12.34,-56.78&ll=12.34,-56.78&utm_source=x"))
    }
}
