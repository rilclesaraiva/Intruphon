package com.intruphon.app.data.download

import com.intruphon.app.data.media.DownloadOption
import com.intruphon.app.data.media.Kind
import com.intruphon.app.data.media.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRetryTest {
    private fun option(id: String, kind: Kind = Kind.AUDIO, format: String = "M4A", quality: String = "128 kbps", ext: String = "m4a") =
        DownloadOption(id, kind, format, quality, ext, "audio/mp4", null, Plan.AudioM4a("https://x/$id"))

    private fun record(optionId: String = "", format: String = "", quality: String = "128 kbps", link: String = "https://x/v", kind: Kind = Kind.AUDIO, ext: String = "m4a") =
        DownloadRecord(1, "T", kind, ext, quality, link, format = format, optionId = optionId)

    @Test fun savedOptionIdWins() {
        val options = listOf(option("a", quality = "50 kbps"), option("b"))
        assertEquals("a", matchSaved(options, record(optionId = "a", quality = "128 kbps"))?.id)
    }

    @Test fun withoutAnIdTheSameKindQualityAndExtensionMatches() {
        val options = listOf(option("a", format = "MP3", ext = "mp3"), option("b"))
        assertEquals("b", matchSaved(options, record())?.id)
    }

    @Test fun formatNarrowsTheMatchWhenKnown() {
        val options = listOf(option("a", format = "WEBM", ext = "m4a"), option("b"))
        assertEquals("b", matchSaved(options, record(format = "M4A"))?.id)
    }

    @Test fun noChoiceOrNoEqualOptionGivesNull() {
        assertNull(matchSaved(listOf(option("a")), record(quality = "")))
        assertNull(matchSaved(listOf(option("a", quality = "50 kbps")), record()))
        assertNull(matchSaved(listOf(option("a", kind = Kind.VIDEO)), record()))
    }

    @Test fun sameDownloadNeedsLinkKindQualityAndExtension() {
        assertTrue(sameDownload(record(), record()))
        assertFalse(sameDownload(record(), record(link = "https://x/other")))
        assertFalse(sameDownload(record(), record(quality = "50 kbps")))
        assertFalse(sameDownload(record(), record(kind = Kind.VIDEO)))
        assertFalse(sameDownload(record(), record(ext = "mp3")))
        assertFalse(sameDownload(record(quality = ""), record(quality = "")))
    }
}
