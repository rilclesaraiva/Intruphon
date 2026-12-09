package com.intruphon.app.data.stats

import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLogTest {
    @Test fun textKeepsTheWholeAnswer() {
        val text = spotifyText(listOf(SpotifyEntry(0L, "https://open.spotify.com/track/x", 200, "{\"title\":\"Song\"}")))
        assertTrue(text.contains("HTTP 200"))
        assertTrue(text.contains("{\"title\":\"Song\"}"))
    }
}
