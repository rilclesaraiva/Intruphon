package com.intruphon.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyPageTest {
    private fun hit(artist: String?) = SearchHit(PlaylistEntry("https://www.youtube.com/watch?v=$artist", "t", artist, 100, null), music = true)

    @Test fun metasDecodeEntitiesAndTakeTheFirstOfAKey() {
        val html = """<meta property="og:title" content="Rock &amp; Roll &#39;n&#x27; Co"><meta content="second" property="og:title"><meta name="X" content='single'>"""
        val m = SpotifyPage.metas(html)
        assertEquals("Rock & Roll 'n' Co", m["og:title"])
        assertEquals("single", m["x"])
    }

    @Test fun queriesTryArtistFirstThenTheTitle() {
        assertEquals(listOf("Starjunk 95 Groove District", "Groove District"), SpotifyPage.queries(SpotifyTrack("Groove District", "Starjunk 95", null)))
        assertEquals(listOf("Groove District"), SpotifyPage.queries(SpotifyTrack("  Groove   District ", null, null)))
    }

    @Test fun sameArtistIgnoresCaseAccentsAndPunctuation() {
        assertTrue(SpotifyPage.sameArtist("PATRICIA JANECKOVA - Topic", "Patricia Janečková"))
        assertTrue(SpotifyPage.sameArtist("Starjunk 95", "Someone, Starjunk 95"))
        assertFalse(SpotifyPage.sameArtist("Ennio Morricone", "Patricia Janečková"))
        assertFalse(SpotifyPage.sameArtist(null, "Patricia Janečková"))
        assertFalse(SpotifyPage.sameArtist("Anyone", null))
    }

    @Test fun pickMatchSkipsOtherArtistsAndKeepsOrder() {
        val hits = listOf(hit("Ennio Morricone"), hit("Patricia Janečková"), hit("Patricia Janečková - Topic"))
        assertSame(hits[1], SpotifyPage.pickMatch(hits, "Patricia Janečková"))
        assertNull(SpotifyPage.pickMatch(hits, "Nobody"))
        assertNull(SpotifyPage.pickMatch(hits, null))
    }
}
