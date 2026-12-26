package com.intruphon.app.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUserAgentTest {
    private fun url(client: String) = "https://rr1---sn-x.googlevideo.com/videoplayback?expire=1&itag=140&c=$client&txp=1"

    @Test fun eachYoutubeClientGetsItsOwnAgent() {
        assertTrue(StreamUserAgent.forUrl(url("VISIONOS")).startsWith("com.google.visionos.youtube/"))
        assertTrue(StreamUserAgent.forUrl(url("ANDROID")).startsWith("com.google.android.youtube/"))
        assertTrue(StreamUserAgent.forUrl(url("IOS")).startsWith("com.google.ios.youtube/"))
    }

    @Test fun anyOtherAddressKeepsTheAppAgent() {
        assertEquals(Http.USER_AGENT, StreamUserAgent.forUrl(url("WEB")))
        assertEquals(Http.USER_AGENT, StreamUserAgent.forUrl("https://example.com/file.m4a"))
    }
}
