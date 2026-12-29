package io.directdl.manager.app.util

import java.net.URI
import java.util.Locale

sealed class UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult()
    data class Invalid(val reasonArabic: String) : UrlValidationResult()
}

object UrlValidator {

    private val BLOCKED_HOSTS = listOf(
        "youtube.com", "youtu.be", "m.youtube.com", "music.youtube.com",
        "tiktok.com", "vm.tiktok.com", "vt.tiktok.com",
        "instagram.com", "instagr.am",
        "facebook.com", "fb.watch", "fb.com", "m.facebook.com"
    )

    private val STREAM_EXTENSIONS = listOf(".m3u8", ".mpd", ".f4m", ".ism", ".isml")

    fun validate(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("الرجاء إدخال رابط صالح")
        }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult.Invalid("صيغة الرابط غير صحيحة")
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return UrlValidationResult.Invalid("يدعم التطبيق روابط HTTP و HTTPS المباشرة فقط")
        }

        val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.")
            ?: return UrlValidationResult.Invalid("الرابط لا يحتوي على اسم نطاق صالح")

        if (BLOCKED_HOSTS.any { host == it || host.endsWith(".$it") }) {
            return UrlValidationResult.Invalid(
                "هذا الموقع غير مدعوم. يدعم التطبيق روابط الملفات المباشرة فقط."
            )
        }

        val pathAndQuery = ((uri.path ?: "") + "?" + (uri.query ?: "")).lowercase(Locale.ROOT)
        if (STREAM_EXTENSIONS.any { pathAndQuery.contains("$it?") || pathAndQuery.endsWith(it) || (uri.path ?: "").lowercase(Locale.ROOT).endsWith(it) }) {
            return UrlValidationResult.Invalid(
                "روابط البث المجزأ (HLS/DASH مثل m3u8/mpd) غير مدعومة."
            )
        }

        return UrlValidationResult.Valid(trimmed)
    }

    fun isSupportedUrl(rawUrl: String): Boolean = validate(rawUrl) is UrlValidationResult.Valid

    fun isStreamUrl(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase(Locale.ROOT).substringBefore('#')
        val path = lower.substringBefore('?')
        return STREAM_EXTENSIONS.any { path.endsWith(it) } ||
            lower.contains(".m3u8?") || lower.contains(".mpd?")
    }

    fun extractFirstUrl(text: String): String? {
        val regex = Regex("https?://[^\\s<>\"']+")
        return regex.find(text)?.value?.trimEnd('.', ',', ';', ')', ']')
    }
}
