package io.directdl.manager.app

import io.directdl.manager.app.util.FormatUtils
import io.directdl.manager.app.util.MediaCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class FormatUtilsTest {

    @Test
    fun detectsDirectVideoAudioAndSubtitleUrls() {
        assertTrue(FormatUtils.isDirectMediaUrl("https://cdn.example.com/movie.mp4"))
        assertTrue(FormatUtils.isDirectMediaUrl("https://cdn.example.com/show.mkv"))
        assertTrue(FormatUtils.isDirectMediaUrl("https://cdn.example.com/audio.mp3"))
        assertTrue(FormatUtils.isDirectMediaUrl("https://cdn.example.com/ar.srt"))
        assertTrue(FormatUtils.isDirectMediaUrl("https://cdn.example.com/download.php?file=sub_ar.srt"))
        assertTrue(FormatUtils.isDirectMediaUrl("https://cdn.example.com/get?name=ep1.mp4"))
        assertFalse(FormatUtils.isDirectMediaUrl("https://cdn.example.com/stream.m3u8"))
        assertFalse(FormatUtils.isDirectMediaUrl("https://www.youtube.com/watch?v=123"))
    }

    @Test
    fun overridesWrongMp4ExtensionWhenSubtitleIsDetectedByMimeOrQuery() {
        val byMime = FormatUtils.resolveFileNameAndMime(
            url = "https://cdn.vodo.example/track_01.mp4",
            contentType = "text/vtt; charset=utf-8"
        )
        assertEquals("track_01.vtt", byMime.fileName)
        assertEquals("vtt", byMime.extension)
        assertEquals("text/vtt", byMime.mimeType)
        assertEquals(MediaCategory.SUBTITLE, byMime.category)

        val byQuery = FormatUtils.resolveFileNameAndMime(
            url = "https://cdn.example.com/file.mp4?sub=episode1_ar.srt",
            contentType = "application/octet-stream"
        )
        assertEquals("episode1_ar.srt", byQuery.fileName)
        assertEquals("srt", byQuery.extension)
        assertEquals("application/x-subrip", byQuery.mimeType)
        assertEquals(MediaCategory.SUBTITLE, byQuery.category)

        val byHint = FormatUtils.resolveFileNameAndMime(
            url = "https://cdn.example.com/track.mp4",
            contentType = "video/mp4",
            isSubtitleHint = true
        )
        assertEquals("track.srt", byHint.fileName)
        assertEquals(MediaCategory.SUBTITLE, byHint.category)
    }

    @Test
    fun sniffsWebVttContentEvenIfNamedMp4() {
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:04.000\nمرحبا بكم\n".toByteArray(StandardCharsets.UTF_8)
        val sniffed = FormatUtils.sniffSubtitleFormat(vtt)
        assertNotNull(sniffed)
        assertEquals("vtt", sniffed!!.extension)
        assertEquals("text/vtt", sniffed.mimeType)
    }

    @Test
    fun sniffsSrtContentWithUtf8Bom() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val srt = "1\r\n00:00:02,500 --> 00:00:05,000\r\nأهلاً وسهلاً\r\n".toByteArray(StandardCharsets.UTF_8)
        val sniffed = FormatUtils.sniffSubtitleFormat(bom + srt)
        assertNotNull(sniffed)
        assertEquals("srt", sniffed!!.extension)
        assertEquals("application/x-subrip", sniffed.mimeType)
    }

    @Test
    fun sniffsAssSubtitleContent() {
        val ass = "[Script Info]\nTitle: Arabic Sub\n[V4+ Styles]\nFormat: Name\n".toByteArray(StandardCharsets.UTF_8)
        val sniffed = FormatUtils.sniffSubtitleFormat(ass)
        assertNotNull(sniffed)
        assertEquals("ass", sniffed!!.extension)
        assertEquals("text/x-ssa", sniffed.mimeType)
    }

    @Test
    fun doesNotMistakeRealMp4BinaryHeaderForSubtitle() {
        val mp4Header = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte()
        )
        assertNull(FormatUtils.sniffSubtitleFormat(mp4Header))
    }

    @Test
    fun decodesWindows1256ArabicSubtitleProperly() {
        val arabicText = "مرحبا بالعالم"
        val win1256Bytes = arabicText.toByteArray(Charset.forName("windows-1256"))
        assertEquals(arabicText, FormatUtils.decodeSubtitleText(win1256Bytes))
    }
}
