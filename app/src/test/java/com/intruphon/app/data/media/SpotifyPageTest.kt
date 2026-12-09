package com.intruphon.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyPageTest {
    private fun hit(artist: String?, seconds: Long = 100) = SearchHit(PlaylistEntry("https://www.youtube.com/watch?v=$artist$seconds", "t", artist, seconds, null), music = true)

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
        assertEquals(Pick(hits[1], false), SpotifyPage.pickMatch(hits, "Patricia Janečková", null))
        assertNull(SpotifyPage.pickMatch(hits, "Nobody", 247))
        assertNull(SpotifyPage.pickMatch(hits, null, 247))
    }

    @Test fun spotifyTagsReplaceTheVideoOnes() {
        val video = MediaInfo("Long upload title", TrackMetadata("Long upload title", "Channel", "Long upload title", 2020, "https://youtu.be/x", "https://yt/frame.jpg"), emptyList())
        val tagged = SpotifyPage.applyTags(video, SpotifyTrack("Song", "Artist", "https://spotify/640", 247, 2011))
        assertEquals(TrackMetadata("Song", "Artist", "Song", 2011, "https://youtu.be/x", "https://spotify/640"), tagged.metadata)
        assertEquals("Long upload title", tagged.title)
    }

    @Test fun whatSpotifyDidNotSayStaysAsTheVideoHadIt() {
        val video = MediaInfo("T", TrackMetadata("T", "Channel", "T", 2020, "https://youtu.be/x", "https://yt/frame.jpg"), emptyList())
        val tagged = SpotifyPage.applyTags(video, SpotifyTrack("Song", null, null, null, null))
        assertEquals(TrackMetadata("Song", "Channel", "Song", 2020, "https://youtu.be/x", "https://yt/frame.jpg"), tagged.metadata)
    }

    @Test fun pickMatchPrefersTheSameArtistAndLength() {
        val hits = listOf(hit("Ennio Morricone", 247), hit("Patricia Janečková", 600), hit("Patricia Janečková - Topic", 250))
        assertEquals(Pick(hits[2], true), SpotifyPage.pickMatch(hits, "Patricia Janečková", 247))
    }

    @Test fun pickMatchFallsBackToTheArtistAloneWhenNoLengthFits() {
        val hits = listOf(hit("Patricia Janečková", 600), hit("Patricia Janečková", 0))
        assertEquals(Pick(hits[0], false), SpotifyPage.pickMatch(hits, "Patricia Janečková", 247))
    }
}
