package com.intruphon.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinksTest {
    @Test fun trackLink() = assertEquals("4cOdK2wGLETKBW3PvgPWqT", SpotifyLinks.trackId("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=abc123"))
    @Test fun trackLinkWithLanguage() = assertEquals("4cOdK2wGLETKBW3PvgPWqT", SpotifyLinks.trackId("https://open.spotify.com/intl-pt/track/4cOdK2wGLETKBW3PvgPWqT"))
    @Test fun albumAndPlaylistAreNotTracks() {
        assertFalse(SpotifyLinks.isTrack("https://open.spotify.com/album/4cOdK2wGLETKBW3PvgPWqT"))
        assertFalse(SpotifyLinks.isTrack("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
    }
    @Test fun otherSitesAreNotTracks() = assertFalse(SpotifyLinks.isTrack("https://example.com/track/4cOdK2wGLETKBW3PvgPWqT"))
    @Test fun trackIsRecognised() = assertTrue(SpotifyLinks.isTrack("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"))
    @Test fun queryIsTidied() = assertEquals("Song - Artist", SpotifyLinks.queryFromTitle("  Song   -\n Artist "))
    @Test fun emptyTitleHasNoQuery() {
        assertNull(SpotifyLinks.queryFromTitle("   "))
        assertNull(SpotifyLinks.queryFromTitle(null))
    }
    @Test fun queryIsCut() = assertEquals(200, SpotifyLinks.queryFromTitle("a".repeat(500))?.length)
}
