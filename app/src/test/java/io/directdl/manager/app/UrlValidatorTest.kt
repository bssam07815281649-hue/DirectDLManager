package io.directdl.manager.app

import io.directdl.manager.app.util.UrlValidationResult
import io.directdl.manager.app.util.UrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun acceptsValidDirectHttpAndHttpsUrls() {
        assertTrue(UrlValidator.validate("https://example.com/movies/ep1.mp4") is UrlValidationResult.Valid)
        assertTrue(UrlValidator.validate("http://cdn.example.org/file.srt") is UrlValidationResult.Valid)
    }

    @Test
    fun rejectsHlsAndDashStreams() {
        assertTrue(UrlValidator.validate("https://example.com/live/master.m3u8") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("https://example.com/video/manifest.mpd?token=abc") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.isStreamUrl("https://cdn.example.com/stream.m3u8?exp=123"))
    }

    @Test
    fun rejectsUnsupportedSocialHosts() {
        assertFalse(UrlValidator.isSupportedUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(UrlValidator.isSupportedUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertFalse(UrlValidator.isSupportedUrl("https://www.tiktok.com/@user/video/123"))
        assertFalse(UrlValidator.isSupportedUrl("https://www.instagram.com/reel/abc"))
        assertFalse(UrlValidator.isSupportedUrl("https://www.facebook.com/watch/?v=123"))
    }

    @Test
    fun rejectsNonHttpSchemesAndEmptyStrings() {
        assertTrue(UrlValidator.validate("") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("ftp://example.com/file.mp4") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("javascript:alert(1)") is UrlValidationResult.Invalid)
    }

    @Test
    fun extractsFirstUrlFromSharedText() {
        val url = UrlValidator.extractFirstUrl("شاهد هذا الملف https://cdn.example.com/ep2.mp4 الآن!")
        assertEquals("https://cdn.example.com/ep2.mp4", url)
    }
}
