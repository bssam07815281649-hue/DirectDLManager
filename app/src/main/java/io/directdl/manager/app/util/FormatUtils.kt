package io.directdl.manager.app.util

import java.net.URLDecoder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class MediaCategory(val arabicLabel: String) {
    VIDEO("فيديو"),
    AUDIO("صوت"),
    SUBTITLE("ترجمة"),
    DOCUMENT("مستند"),
    ARCHIVE("أرشيف"),
    OTHER("ملف")
}

data class ResolvedFileInfo(
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val category: MediaCategory
)

data class SniffedSubtitle(
    val extension: String,
    val mimeType: String
)

object FormatUtils {

    val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp", "avi", "flv", "ts")
    val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus")
    val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa", "sub", "sbv", "lrc")
    val DOCUMENT_EXTENSIONS = setOf("pdf", "doc", "docx", "txt", "epub", "ppt", "pptx", "xls", "xlsx")
    val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "apk")

    val EXT_TO_MIME: Map<String, String> = mapOf(
        // Subtitles
        "srt" to "application/x-subrip",
        "vtt" to "text/vtt",
        "ass" to "text/x-ssa",
        "ssa" to "text/x-ssa",
        "sub" to "application/x-subrip",
        "sbv" to "text/plain",
        "lrc" to "text/plain",
        // Video
        "mp4" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "m4v" to "video/x-m4v",
        "3gp" to "video/3gpp",
        "avi" to "video/x-msvideo",
        "flv" to "video/x-flv",
        "ts" to "video/mp2t",
        // Audio
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "flac" to "audio/flac",
        "aac" to "audio/aac",
        "opus" to "audio/opus",
        // Documents & Archives
        "pdf" to "application/pdf",
        "txt" to "text/plain",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "epub" to "application/epub+zip",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "tar" to "application/x-tar",
        "gz" to "application/gzip",
        "apk" to "application/vnd.android.package-archive"
    )

    private val MIME_TO_EXT: Map<String, String> = mapOf(
        "application/x-subrip" to "srt",
        "text/srt" to "srt",
        "application/srt" to "srt",
        "text/vtt" to "vtt",
        "text/webvtt" to "vtt",
        "text/x-ssa" to "ass",
        "text/x-ass" to "ass",
        "application/x-ass" to "ass",
        "application/x-ssa" to "ssa",
        "video/mp4" to "mp4",
        "video/x-matroska" to "mkv",
        "video/webm" to "webm",
        "video/quicktime" to "mov",
        "video/x-m4v" to "m4v",
        "video/3gpp" to "3gp",
        "video/x-msvideo" to "avi",
        "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a",
        "audio/x-m4a" to "m4a",
        "audio/wav" to "wav",
        "audio/ogg" to "ogg",
        "audio/flac" to "flac",
        "audio/aac" to "aac",
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/vnd.rar" to "rar",
        "application/x-7z-compressed" to "7z",
        "application/vnd.android.package-archive" to "apk"
    )

    private val FILE_QUERY_KEYS = listOf(
        "file", "filename", "name", "sub", "subtitle", "subtitles", "caption", "title", "dl", "download"
    )

    private val SRT_TIMESTAMP_REGEX = Regex(
        """\d{1,2}:\d{2}:\d{2}[,.]\d{2,3}\s*-->\s*\d{1,2}:\d{2}:\d{2}[,.]\d{2,3}"""
    )
    private val VTT_TIMESTAMP_REGEX = Regex(
        """\d{2}:\d{2}\.\d{3}\s*-->\s*\d{2}:\d{2}\.\d{3}"""
    )
    private val MICRODVD_REGEX = Regex("""^\s*\{\d+}\{\d+}.+""", RegexOption.MULTILINE)
    private val LRC_REGEX = Regex("""^\s*\[\d{2}:\d{2}\.\d{2,3}]""", RegexOption.MULTILINE)

    fun categoryForExtension(ext: String): MediaCategory {
        val clean = ext.lowercase(Locale.ROOT).trimStart('.')
        return when (clean) {
            in VIDEO_EXTENSIONS -> MediaCategory.VIDEO
            in AUDIO_EXTENSIONS -> MediaCategory.AUDIO
            in SUBTITLE_EXTENSIONS -> MediaCategory.SUBTITLE
            in DOCUMENT_EXTENSIONS -> MediaCategory.DOCUMENT
            in ARCHIVE_EXTENSIONS -> MediaCategory.ARCHIVE
            else -> MediaCategory.OTHER
        }
    }

    fun categoryForMime(mimeType: String?): MediaCategory {
        val clean = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (clean.contains("subrip") || clean.contains("vtt") || clean.contains("ssa") || clean.contains("ass")) {
            return MediaCategory.SUBTITLE
        }
        val ext = MIME_TO_EXT[clean]
        if (ext != null) return categoryForExtension(ext)
        return when {
            clean.startsWith("video/") -> MediaCategory.VIDEO
            clean.startsWith("audio/") -> MediaCategory.AUDIO
            else -> MediaCategory.OTHER
        }
    }

    fun mimeForExtension(ext: String): String {
        val clean = ext.lowercase(Locale.ROOT).trimStart('.')
        return EXT_TO_MIME[clean] ?: "application/octet-stream"
    }

    fun extensionForMime(mimeType: String?): String? {
        val clean = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return MIME_TO_EXT[clean]
    }

    fun extractQueryParamFileName(url: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null
        val pairs = query.split('&')
        for (pair in pairs) {
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            if (key in FILE_QUERY_KEYS) {
                val rawValue = pair.substringAfter('=', "")
                if (rawValue.isNotBlank()) {
                    val decoded = try {
                        URLDecoder.decode(rawValue, "UTF-8")
                    } catch (_: Exception) {
                        rawValue
                    }
                    val base = decoded.substringAfterLast('/').substringAfterLast('\\').trim()
                    if (base.isNotEmpty()) return base
                }
            }
        }
        return null
    }

    fun extractExtension(nameOrUrl: String): String {
        val withoutHash = nameOrUrl.substringBefore('#')
        val withoutQuery = withoutHash.substringBefore('?')
        val lastSegment = withoutQuery.substringAfterLast('/').substringAfterLast('\\')
        val dot = lastSegment.lastIndexOf('.')
        if (dot <= 0 || dot == lastSegment.length - 1) return ""
        val ext = lastSegment.substring(dot + 1).lowercase(Locale.ROOT)
        return if (ext.length in 1..6 && ext.all { it.isLetterOrDigit() }) ext else ""
    }

    fun isDirectMediaUrl(url: String, mimeHint: String? = null): Boolean {
        if (!UrlValidator.isSupportedUrl(url)) return false
        val pathExt = extractExtension(url)
        if (pathExt in VIDEO_EXTENSIONS || pathExt in AUDIO_EXTENSIONS || pathExt in SUBTITLE_EXTENSIONS) {
            return true
        }
        val queryName = extractQueryParamFileName(url)
        if (queryName != null) {
            val qExt = extractExtension(queryName)
            if (qExt in VIDEO_EXTENSIONS || qExt in AUDIO_EXTENSIONS || qExt in SUBTITLE_EXTENSIONS) {
                return true
            }
        }
        val lowerUrl = url.lowercase(Locale.ROOT)
        if (lowerUrl.contains("subtitle") || lowerUrl.contains("/subs/") || lowerUrl.contains("caption")) {
            if (!lowerUrl.endsWith(".html") && !lowerUrl.endsWith(".php") && !lowerUrl.endsWith(".js") && !lowerUrl.endsWith(".css")) {
                return true
            }
        }
        if (mimeHint != null) {
            val cat = categoryForMime(mimeHint)
            if (cat == MediaCategory.VIDEO || cat == MediaCategory.AUDIO || cat == MediaCategory.SUBTITLE) {
                return true
            }
        }
        return false
    }

    fun extractFileNameFromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)""").find(header)
        if (utf8Match != null) {
            return try {
                URLDecoder.decode(utf8Match.groupValues[1].trim().trim('"'), "UTF-8")
            } catch (_: Exception) {
                utf8Match.groupValues[1].trim().trim('"')
            }
        }
        val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.get(1)?.trim()
    }

    fun sanitizeFileName(name: String): String {
        return name
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .ifEmpty { "download_${System.currentTimeMillis()}" }
    }

    fun replaceExtension(fileName: String, newExt: String): String {
        val cleanExt = newExt.lowercase(Locale.ROOT).trimStart('.')
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        return "$base.$cleanExt"
    }

    /**
     * Resolves the true file name, extension, MIME type, and category.
     * Prevents subtitles from being erroneously saved with a `.mp4` extension when
     * the server MIME type, Content-Disposition, or query param reveals a subtitle format.
     */
    fun resolveFileNameAndMime(
        url: String,
        contentDisposition: String? = null,
        contentType: String? = null,
        suggestedName: String? = null,
        isSubtitleHint: Boolean = false
    ): ResolvedFileInfo {
        val cdName = extractFileNameFromContentDisposition(contentDisposition)
        val queryName = extractQueryParamFileName(url)
        val pathName = try {
            URLDecoder.decode(
                url.substringBefore('#').substringBefore('?').substringAfterLast('/'),
                "UTF-8"
            )
        } catch (_: Exception) {
            url.substringBefore('#').substringBefore('?').substringAfterLast('/')
        }

        val cleanContentType = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        val mimeExt = extensionForMime(cleanContentType)

        val candidateRaw = listOfNotNull(
            cdName?.takeIf { it.isNotBlank() },
            queryName?.takeIf { it.isNotBlank() },
            suggestedName?.takeIf { it.isNotBlank() },
            pathName.takeIf { it.isNotBlank() }
        ).firstOrNull() ?: "file_${System.currentTimeMillis()}"

        var fileName = sanitizeFileName(candidateRaw)
        var currentExt = extractExtension(fileName)

        // Check if query name or CD name explicitly has a subtitle extension
        val cdExt = cdName?.let { extractExtension(it) }.orEmpty()
        val queryExt = queryName?.let { extractExtension(it) }.orEmpty()
        val trueSubExt = listOfNotNull(
            mimeExt?.takeIf { it in SUBTITLE_EXTENSIONS },
            cdExt.takeIf { it in SUBTITLE_EXTENSIONS },
            queryExt.takeIf { it in SUBTITLE_EXTENSIONS },
            currentExt.takeIf { it in SUBTITLE_EXTENSIONS }
        ).firstOrNull()

        if (trueSubExt != null) {
            // Even if the filename had `.mp4`, override with the real subtitle extension!
            fileName = replaceExtension(fileName, trueSubExt)
            currentExt = trueSubExt
        } else if (isSubtitleHint && (currentExt.isEmpty() || currentExt == "mp4" || currentExt == "txt" || currentExt == "bin")) {
            fileName = replaceExtension(fileName, "srt")
            currentExt = "srt"
        } else if (currentExt.isEmpty() || currentExt == "php" || currentExt == "aspx" || currentExt == "bin") {
            val resolvedExt = mimeExt ?: if (isSubtitleHint) "srt" else "mp4"
            fileName = replaceExtension(fileName, resolvedExt)
            currentExt = resolvedExt
        }

        val finalMime = EXT_TO_MIME[currentExt]
            ?: cleanContentType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: "application/octet-stream"

        return ResolvedFileInfo(
            fileName = fileName,
            extension = currentExt,
            mimeType = finalMime,
            category = categoryForExtension(currentExt)
        )
    }

    /**
     * Magic-byte / text sniffing to detect subtitle files even when a server
     * serves them as `.mp4` or `video/mp4` or `application/octet-stream`.
     */
    fun sniffSubtitleFormat(bytes: ByteArray): SniffedSubtitle? {
        if (bytes.isEmpty()) return null
        val sampleLen = minOf(bytes.size, 4096)
        val slice = bytes.copyOfRange(0, sampleLen)

        // Binary MP4/MKV/AVI/WebM signatures must immediately NOT be treated as subtitles
        if (slice.size >= 12) {
            val ftyp = String(slice, 4, 4, StandardCharsets.US_ASCII)
            if (ftyp == "ftyp" || ftyp == "moov" || ftyp == "mdat" || ftyp == "wide") return null
        }
        if (slice.size >= 4) {
            // EBML header for MKV/WebM: 0x1A 0x45 0xDF 0xA3
            if ((slice[0].toInt() and 0xFF) == 0x1A &&
                (slice[1].toInt() and 0xFF) == 0x45 &&
                (slice[2].toInt() and 0xFF) == 0xDF &&
                (slice[3].toInt() and 0xFF) == 0xA3
            ) return null
        }

        // Reject if there are lots of NUL bytes (binary file)
        val nullCount = slice.count { it.toInt() == 0 }
        if (nullCount > sampleLen / 10) return null

        val text = decodeSubtitleText(slice).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (text.isEmpty()) return null

        // 1. WebVTT
        if (text.startsWith("WEBVTT", ignoreCase = true) ||
            (text.contains("WEBVTT") && (SRT_TIMESTAMP_REGEX.containsMatchIn(text) || VTT_TIMESTAMP_REGEX.containsMatchIn(text)))
        ) {
            return SniffedSubtitle("vtt", "text/vtt")
        }

        // 2. ASS / SSA
        if (text.contains("[Script Info]", ignoreCase = true) ||
            text.contains("[V4+ Styles]", ignoreCase = true) ||
            text.contains("[V4 Styles]", ignoreCase = true) ||
            text.contains("Dialogue:", ignoreCase = true) && text.contains("Format:", ignoreCase = true)
        ) {
            return SniffedSubtitle("ass", "text/x-ssa")
        }

        // 3. SRT (timestamp arrow `-->` with comma/dot milliseconds)
        if (SRT_TIMESTAMP_REGEX.containsMatchIn(text)) {
            return if (text.contains(',') || Regex("""^\d+\s*\r?\n""", RegexOption.MULTILINE).containsMatchIn(text)) {
                SniffedSubtitle("srt", "application/x-subrip")
            } else {
                SniffedSubtitle("vtt", "text/vtt")
            }
        }

        // 4. MicroDVD .sub
        if (MICRODVD_REGEX.containsMatchIn(text)) {
            return SniffedSubtitle("sub", "application/x-subrip")
        }

        // 5. LRC lyrics/subs
        if (LRC_REGEX.findAll(text).count() >= 2) {
            return SniffedSubtitle("lrc", "text/plain")
        }

        return null
    }

    /**
     * Decodes subtitle bytes cleanly, handling UTF-8 BOM, valid UTF-8,
     * and Windows-1256 (common for Arabic `.srt` files).
     */
    fun decodeSubtitleText(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // Strip UTF-8 BOM
        val offset = if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) 3 else 0

        val payload = if (offset > 0) bytes.copyOfRange(offset, bytes.size) else bytes
        val utf8 = String(payload, StandardCharsets.UTF_8)
        // If UTF-8 produced replacement chars (U+FFFD), fallback to Windows-1256 for Arabic
        return if (utf8.contains('\uFFFD')) {
            try {
                String(payload, Charset.forName("windows-1256"))
            } catch (_: Exception) {
                utf8
            }
        } else {
            utf8
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "غير معروف"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun badgeLabel(category: MediaCategory, extension: String): String {
        val extUpper = extension.uppercase(Locale.ROOT).ifEmpty { "FILE" }
        return "${category.arabicLabel} • $extUpper"
    }
}
