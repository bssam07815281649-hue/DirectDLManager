package io.directdl.manager.app

import io.directdl.manager.app.util.ContentKind
import io.directdl.manager.app.util.MediaCategory
import io.directdl.manager.app.util.MediaMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaMetadataParserTest {

    @Test
    fun parsesStandardEnglishSeriesSeasonAndEpisode() {
        val meta = MediaMetadataParser.parse(
            fileName = "Breaking.Bad.S02E05.1080p.WEB-DL.x264.mp4",
            category = MediaCategory.VIDEO
        )
        assertEquals(ContentKind.SERIES, meta.kind)
        assertEquals("Breaking Bad", meta.title)
        assertEquals(2, meta.seasonNumber)
        assertEquals(5, meta.episodeNumber)
        assertEquals("Series/Breaking Bad/Season_2", meta.relativeFolderSegment())
    }

    @Test
    fun parsesArabicSeriesWithOrdinalSeasonAndEpisode() {
        val meta = MediaMetadataParser.parse(
            fileName = "video_98341.mp4",
            pageTitle = "مسلسل الاختيار الموسم الثاني الحلقة ٧ - Vodo",
            category = MediaCategory.VIDEO
        )
        assertEquals(ContentKind.SERIES, meta.kind)
        assertEquals(2, meta.seasonNumber)
        assertEquals(7, meta.episodeNumber)
        assertEquals("الاختيار", meta.title)
    }

    @Test
    fun parsesNxNFormat() {
        val meta = MediaMetadataParser.parse(
            fileName = "Dark_1x03_HD.mp4",
            category = MediaCategory.VIDEO
        )
        assertEquals(ContentKind.SERIES, meta.kind)
        assertEquals("Dark", meta.title)
        assertEquals(1, meta.seasonNumber)
        assertEquals(3, meta.episodeNumber)
    }

    @Test
    fun parsesMovieWithYear() {
        val meta = MediaMetadataParser.parse(
            fileName = "Interstellar.2014.1080p.BluRay.mp4",
            category = MediaCategory.VIDEO
        )
        assertEquals(ContentKind.MOVIE, meta.kind)
        assertEquals("Interstellar", meta.title)
        assertEquals(2014, meta.year)
        assertEquals("Movies/Interstellar", meta.relativeFolderSegment())
    }
}
