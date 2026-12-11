package com.intruphon.app.data.download

import com.intruphon.app.data.media.DownloadOption
import com.intruphon.app.data.media.Kind
import com.intruphon.app.data.media.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OptionMatchTest {
    private fun option(id: String, kind: Kind = Kind.AUDIO, format: String = "M4A", quality: String = "128 kbps", plan: Plan = Plan.AudioM4a("https://x/$id")) =
        DownloadOption(id, kind, format, quality, "m4a", "audio/mp4", null, plan)

    @Test fun sameIdWins() {
        val wanted = option("a")
        assertEquals("a", matchOption(listOf(option("b"), option("a", quality = "50 kbps")), wanted)?.id)
    }

    @Test fun otherwiseSameKindFormatAndQuality() {
        assertEquals("z", matchOption(listOf(option("y", quality = "50 kbps"), option("z")), option("a"))?.id)
    }

    @Test fun noEquivalentGivesNull() = assertNull(matchOption(listOf(option("y", format = "MP3")), option("a")))

    @Test fun planUrlsListEveryRequest() {
        assertEquals(listOf("u"), planUrls(Plan.Direct("u")))
        assertEquals(listOf("v", "a"), planUrls(Plan.Mux("v", "a", com.intruphon.app.data.media.Container.MP4)))
    }
}
