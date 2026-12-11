package com.intruphon.app.data.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlInfoTest {
    private val url = "https://rr3---sn-abc.googlevideo.com/videoplayback?expire=1000200&c=WEB&itag=140&mime=audio%2Fmp4&sig=SECRETSIGNATURE&pot=TOKENVALUE123&ip=1.2.3.4&n=abcdef"

    @Test fun plainFactsAreShownAndSecretsAreNot() {
        val text = describeStreamUrl(url, 1000000)
        assertTrue(text.contains("c=WEB"))
        assertTrue(text.contains("itag=140"))
        assertTrue(text.contains("mime=audio%2Fmp4"))
        assertTrue(text.contains("sig=<15>"))
        assertTrue(text.contains("pot=<13>"))
        assertTrue(text.contains("has pot=true"))
        assertFalse(text.contains("SECRETSIGNATURE"))
        assertFalse(text.contains("TOKENVALUE123"))
        assertFalse(text.contains("1.2.3.4"))
        assertFalse(text.contains("abcdef"))
    }

    @Test fun expireSaysHowLongAway() {
        assertTrue(describeStreamUrl(url, 1000000).contains("expire=1000200 (in 200s)"))
        assertTrue(describeStreamUrl(url, 1000500).contains("expire=1000200 (300s ago)"))
    }

    @Test fun noPotIsSaid() = assertTrue(describeStreamUrl("https://h.googlevideo.com/videoplayback?c=ANDROID", 0).contains("has pot=false"))
}
