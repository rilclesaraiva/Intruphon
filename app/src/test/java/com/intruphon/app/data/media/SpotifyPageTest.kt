package com.intruphon.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyPageTest {
    private val page = """<html><head><title>Groove District - song and lyrics by Starjunk 95 | Spotify</title>
        <meta property="og:title" content="Groove District"/>
        <meta property="og:description" content="Starjunk 95 · Groove District · Song · 2021"/>
        <meta property="og:image" content="https://i.scdn.co/image/abc"/>
        <meta name="music:musician_description" content="Starjunk 95"/></head><body></body></html>"""

    @Test fun readsTitleArtistAndCover() =
        assertEquals(SpotifyTrack("Groove District", "Starjunk 95", "https://i.scdn.co/image/abc"), SpotifyPage.parse(page))

    @Test fun artistFromDescriptionWhenThereIsNoMusicianTag() {
        val html = """<meta content="Artist · Song · Song · 2020" property="og:description"><meta content="Song" property="og:title">"""
        assertEquals(SpotifyTrack("Song", "Artist", null), SpotifyPage.parse(html))
    }

    @Test fun decodesEntities() {
        val html = """<meta property="og:title" content="Rock &amp; Roll &#39;n&#x27; Co"><meta name="music:musician_description" content="AC&#47;DC">"""
        assertEquals(SpotifyTrack("Rock & Roll 'n' Co", "AC/DC", null), SpotifyPage.parse(html))
    }

    @Test fun noTitleNoTrack() = assertNull(SpotifyPage.parse("<html><head><title>Spotify</title></head></html>"))

    @Test fun queriesTryArtistFirstThenTheTitle() {
        assertEquals(listOf("Starjunk 95 Groove District", "Groove District"), SpotifyPage.queries(SpotifyTrack("Groove District", "Starjunk 95", null)))
        assertEquals(listOf("Groove District"), SpotifyPage.queries(SpotifyTrack("  Groove   District ", null, null)))
    }
}
