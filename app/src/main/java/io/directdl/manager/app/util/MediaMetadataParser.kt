package io.directdl.manager.app.util

import java.util.Locale

enum class ContentKind(val arabicLabel: String) {
    SERIES("مسلسل"),
    MOVIE("فيلم"),
    OTHER("أخرى")
}

data class ParsedMediaMetadata(
    val kind: ContentKind,
    val title: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val year: Int? = null
) {
    fun displaySubtitle(): String {
        return when (kind) {
            ContentKind.SERIES -> buildString {
                if (seasonNumber != null) append("الموسم $seasonNumber")
                if (episodeNumber != null) {
                    if (isNotEmpty()) append(" • ")
                    append("الحلقة $episodeNumber")
                }
                if (isEmpty()) append("مسلسل")
            }
            ContentKind.MOVIE -> if (year != null) "فيلم • $year" else "فيلم"
            ContentKind.OTHER -> "ملف"
        }
    }

    fun relativeFolderSegment(): String {
        val safeTitle = FormatUtils.sanitizeFileName(title).take(60)
        return when (kind) {
            ContentKind.SERIES -> {
                val seasonFolder = if (seasonNumber != null) "Season_$seasonNumber" else "Episodes"
                "Series/$safeTitle/$seasonFolder"
            }
            ContentKind.MOVIE -> "Movies/$safeTitle"
            ContentKind.OTHER -> "Other"
        }
    }
}

object MediaMetadataParser {

    private val ARABIC_ORDINALS = mapOf(
        "الأول" to 1, "الاول" to 1, "أول" to 1, "اول" to 1,
        "الثاني" to 2, "ثاني" to 2,
        "الثالث" to 3, "ثالث" to 3,
        "الرابع" to 4, "رابع" to 4,
        "الخامس" to 5, "خامس" to 5,
        "السادس" to 6, "سادس" to 6,
        "السابع" to 7, "سابع" to 7,
        "الثامن" to 8, "ثامن" to 8,
        "التاسع" to 9, "تاسع" to 9,
        "العاشر" to 10, "عاشر" to 10
    )

    // S01E02, S1 E2, S01.E02, S01_E02
    private val SXXEXX_REGEX = Regex(
        """(?i)(?:^|[\s._\-\[(])S(\d{1,2})\s*[._\- ]?\s*E(\d{1,3})(?:$|[\s._\-\])])"""
    )

    // 1x02, 02x10
    private val NXNN_REGEX = Regex(
        """(?i)(?:^|[\s._\-\[(])(\d{1,2})x(\d{1,3})(?:$|[\s._\-\])])"""
    )

    // Season 2 / الموسم 2
    private val SEASON_NUM_REGEX = Regex(
        """(?i)(?:season|موسم|الموسم|ج|جزء|الجزء)\s*[._\-:]*\s*(\d{1,2})"""
    )

    // الموسم الثاني
    private val ARABIC_SEASON_ORDINAL_REGEX = Regex(
        """(?:الموسم|موسم|الجزء|جزء)\s+(الأول|الاول|أول|اول|الثاني|ثاني|الثالث|ثالث|الرابع|رابع|الخامس|خامس|السادس|سادس|السابع|سابع|الثامن|ثامن|التاسع|تاسع|العاشر|عاشر)"""
    )

    // Episode 5 / Ep 5 / الحلقة 5 / ح 5
    private val EPISODE_NUM_REGEX = Regex(
        """(?i)(?:episode|ep|حلقة|الحلقة|ح)\s*[._\-:]*\s*(\d{1,3})(?!\d|p\b)"""
    )

    // Year (1950..2035)
    private val YEAR_REGEX = Regex("""(?:^|[\s._\-\[(])((?:19|20)\d{2})(?:$|[\s._\-\])])""")

    private val NOISE_TOKENS_REGEX = Regex(
        """(?i)\b(2160p|1080p|720p|480p|360p|4k|uhd|fhd|hd|sd|web-dl|webdl|webrip|bluray|brrip|bdrip|hdrip|dvdrip|cam|ts|hdtv|x264|x265|h264|h265|hevc|avc|aac|ac3|eac3|dts|mp3|10bit|8bit|hdr|remux|yify|rarbg|vodo|arabseed|cima|mycima|faselhd|translated|subbed|arabic|ar|en|eng|sub|subtitle|mp4|mkv|webm|avi|srt|vtt|ass|ssa)\b"""
    )

    private val ARABIC_NOISE_REGEX = Regex(
        """(مترجم(?:ة)?|مدبلج(?:ة)?|مشاهدة|تحميل|اون لاين|أون لاين|جودة عالية|كامل(?:ة)?|مسلسل|فيلم|فودو|الحلقة\s*\d+|الموسم\s*\d+|ح\s*\d+)"""
    )

    private val SITE_SUFFIX_REGEX = Regex("""\s*[-|–—]\s*(?:Vodo|فودو|Watch|Online|مشاهدة|تحميل).*$""", RegexOption.IGNORE_CASE)

    /**
     * Parses series/season/episode or movie metadata using the file name first,
     * falling back to the originating web page title and URL when the filename is opaque
     * (e.g. `video_98341.mp4` served by Vodo).
     */
    fun parse(
        fileName: String,
        pageTitle: String? = null,
        sourceUrl: String? = null,
        category: MediaCategory = MediaCategory.VIDEO
    ): ParsedMediaMetadata {
        val baseFile = fileName.substringBeforeLast('.')
        val combinedSources = listOfNotNull(
            baseFile.takeIf { it.isNotBlank() && !isOpaqueName(it) },
            pageTitle?.takeIf { it.isNotBlank() },
            baseFile.takeIf { it.isNotBlank() },
            sourceUrl?.substringAfterLast('/')?.substringBefore('?')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
        )

        var season: Int? = null
        var episode: Int? = null
        var year: Int? = null
        var matchedSource: String? = null

        for (src in combinedSources) {
            val normalized = normalizeArabicDigits(src)

            if (season == null || episode == null) {
                val sxe = SXXEXX_REGEX.find(normalized)
                if (sxe != null) {
                    season = sxe.groupValues[1].toIntOrNull()
                    episode = sxe.groupValues[2].toIntOrNull()
                    if (matchedSource == null) matchedSource = normalized
                }
            }
            if (season == null || episode == null) {
                val nxn = NXNN_REGEX.find(normalized)
                if (nxn != null) {
                    season = nxn.groupValues[1].toIntOrNull()
                    episode = nxn.groupValues[2].toIntOrNull()
                    if (matchedSource == null) matchedSource = normalized
                }
            }
            if (season == null) {
                val sMatch = SEASON_NUM_REGEX.find(normalized)
                if (sMatch != null) {
                    season = sMatch.groupValues[1].toIntOrNull()
                    if (matchedSource == null) matchedSource = normalized
                } else {
                    val ordMatch = ARABIC_SEASON_ORDINAL_REGEX.find(normalized)
                    if (ordMatch != null) {
                        season = ARABIC_ORDINALS[ordMatch.groupValues[1]]
                        if (matchedSource == null) matchedSource = normalized
                    }
                }
            }
            if (episode == null) {
                val eMatch = EPISODE_NUM_REGEX.find(normalized)
                if (eMatch != null) {
                    episode = eMatch.groupValues[1].toIntOrNull()
                    if (matchedSource == null) matchedSource = normalized
                }
            }
            if (year == null) {
                val yMatch = YEAR_REGEX.find(normalized)
                if (yMatch != null) {
                    year = yMatch.groupValues[1].toIntOrNull()
                }
            }
            if (season != null && episode != null) break
        }

        val bestTitleSource = when {
            matchedSource != null -> matchedSource
            !pageTitle.isNullOrBlank() -> normalizeArabicDigits(pageTitle)
            else -> normalizeArabicDigits(baseFile)
        }

        val cleanedTitle = cleanTitle(bestTitleSource, year)
            .ifEmpty {
                pageTitle?.let { cleanTitle(normalizeArabicDigits(it), year) }.orEmpty()
            }
            .ifEmpty { baseFile.ifEmpty { "غير مصنف" } }

        val kind = when {
            season != null || episode != null -> ContentKind.SERIES
            category == MediaCategory.VIDEO || category == MediaCategory.SUBTITLE -> ContentKind.MOVIE
            else -> ContentKind.OTHER
        }

        return ParsedMediaMetadata(
            kind = kind,
            title = cleanedTitle,
            seasonNumber = if (kind == ContentKind.SERIES) (season ?: 1) else null,
            episodeNumber = episode,
            year = year
        )
    }

    fun isOpaqueName(name: String): Boolean {
        val clean = name.trim().lowercase(Locale.ROOT)
        if (clean.length < 3) return true
        // Names like "video", "stream", "file", "123456", "a8f9c2e1b3", "ep_9834"
        if (clean in setOf("video", "file", "stream", "download", "media", "watch", "index", "master", "sub", "subtitle", "track")) {
            return true
        }
        if (clean.all { it.isDigit() || it == '_' || it == '-' }) return true
        // Long hex/hash strings
        if (clean.length >= 16 && clean.all { it in 'a'..'f' || it in '0'..'9' || it == '-' || it == '_' }) return true
        return false
    }

    private fun cleanTitle(raw: String, year: Int?): String {
        var text = raw
        text = SITE_SUFFIX_REGEX.replace(text, "")

        // Cut everything from S01E02 / 1x02 / Season / الموسم onward to leave just the show title
        val cutPatterns = listOf(
            SXXEXX_REGEX,
            NXNN_REGEX,
            SEASON_NUM_REGEX,
            ARABIC_SEASON_ORDINAL_REGEX,
            EPISODE_NUM_REGEX
        )
        var earliestCut = text.length
        for (regex in cutPatterns) {
            val match = regex.find(text)
            if (match != null && match.range.first > 1 && match.range.first < earliestCut) {
                earliestCut = match.range.first
            }
        }
        text = text.substring(0, earliestCut)

        if (year != null) {
            text = text.replace(year.toString(), " ")
        }

        text = text
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('[', ' ')
            .replace(']', ' ')
            .replace('(', ' ')
            .replace(')', ' ')
            .replace('{', ' ')
            .replace('}', ' ')

        text = NOISE_TOKENS_REGEX.replace(text, " ")
        text = ARABIC_NOISE_REGEX.replace(text, " ")
        text = text.replace(Regex("""\s+[-–—:]\s*$"""), "")
        text = text.replace(Regex("""^[-–—:]\s+"""), "")
        text = text.replace(Regex("""\s+"""), " ").trim()
        return text
    }

    fun normalizeArabicDigits(input: String): String {
        val out = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '٠', '۰' -> out.append('0')
                '١', '۱' -> out.append('1')
                '٢', '۲' -> out.append('2')
                '٣', '۳' -> out.append('3')
                '٤', '۴' -> out.append('4')
                '٥', '۵' -> out.append('5')
                '٦', '۶' -> out.append('6')
                '٧', '۷' -> out.append('7')
                '٨', '۸' -> out.append('8')
                '٩', '۹' -> out.append('9')
                else -> out.append(ch)
            }
        }
        return out.toString()
    }
}
