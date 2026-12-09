package com.intruphon.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pages below are made up from what a summarizing tool reported, not copies of Spotify's; the device log shows the real one. */
class SpotifyEmbedTest {
    @Test fun titleIsCutAtItsLastDash() {
        assertEquals(EmbedInfo("Groove District", "Starjunk 95", null), SpotifyEmbed.splitTitle("Groove District - Starjunk 95 | Spotify"))
        assertEquals(EmbedInfo("Vtedy na západe - Spiel mir das Lied vom Tod", "Patricia Janečková"), SpotifyEmbed.splitTitle("Vtedy na západe - Spiel mir das Lied vom Tod - Patricia Janečková | Spotify"))
        assertEquals(EmbedInfo(null, null), SpotifyEmbed.splitTitle("Spotify – Web Player"))
    }

    @Test fun artistFromTheTitleOnly() =
        assertEquals(EmbedInfo("Ave Maria", "Patricia Janečková"), SpotifyEmbed.parse("<html><head><title>Ave Maria - Patricia Janečková | Spotify</title></head></html>"))

    @Test fun artistFromLinks() {
        val html = """<title>x</title><h1>Song</h1><h2><a href="/artist/523iXWyHL26prJR3GKjRhx">Starjunk &amp; Co</a>, <a href="/artist/abc123">Other</a></h2>"""
        assertEquals("Starjunk & Co, Other", SpotifyEmbed.artistsFromLinks(html))
        assertEquals("Starjunk & Co, Other", SpotifyEmbed.parse(html).artist)
    }

    @Test fun artistFromDataBeatsTheOthers() {
        val html = """<title>Song - Wrong | Spotify</title><script id="__NEXT_DATA__">{"a":{"artists":[{"name":"Patricia Janečková","uri":"x"},{"name":"Second \"Q\""}],"other":[{"name":"No"}]}}</script>"""
        assertEquals("Patricia Janečková, Second \"Q\"", SpotifyEmbed.artistsFromJson(html))
        assertEquals("Patricia Janečková, Second \"Q\"", SpotifyEmbed.parse(html).artist)
    }

    @Test fun durationFromTheData() {
        val html = """<title>S - A | Spotify</title><script>{"title":"S","artists":[{"name":"A"}],"releaseDate":{"isoString":"2011-11-21T00:00:00Z"},"duration":247506,"isPlayable":true}</script>"""
        assertEquals(247506L, SpotifyEmbed.parse(html).durationMs)
        assertNull(SpotifyEmbed.parse("<title>S - A | Spotify</title>").durationMs)
    }

    @Test fun yearAndBiggestCoverFromTheData() {
        val html = """<script>{"artists":[{"name":"A"}],"releaseDate":{"isoString":"2011-11-21T00:00:00Z"},"image":[{"url":"https://i/300","maxHeight":300,"maxWidth":300},{"url":"https://i/640","maxHeight":640,"maxWidth":640},{"url":"https://i/64","maxHeight":64,"maxWidth":64}]}</script>"""
        val info = SpotifyEmbed.parse(html)
        assertEquals(2011, info.year)
        assertEquals("https://i/640", info.coverUrl)
        assertNull(SpotifyEmbed.parse("<title>S - A | Spotify</title>").coverUrl)
    }

    @Test fun reportHidesAccessTokens() {
        val report = SpotifyEmbed.report("""<script>{"session":{"accessToken":"BQB3secretvalue","isAnonymous":true}}</script>""")
        assertTrue(report.contains("REDACTED"))
        assertTrue(!report.contains("BQB3secretvalue"))
    }

    @Test fun noArtistAnywhere() {
        assertNull(SpotifyEmbed.artistsFromJson("<html></html>"))
        assertNull(SpotifyEmbed.artistsFromLinks("<html></html>"))
        assertNull(SpotifyEmbed.parse("<html><title>Spotify – Web Player</title></html>").artist)
    }

    @Test fun reportListsWhatCouldNameTheArtist() {
        val html = """<title>Song - Art | Spotify</title><meta property="og:title" content="Song"><h1>Song</h1><script id="d" type="application/json">{"artists":[{"name":"Art"}]}</script>"""
        val report = SpotifyEmbed.report(html)
        assertTrue(report.contains("title=Song - Art | Spotify"))
        assertTrue(report.contains("og:title"))
        assertTrue(report.contains("script[id=\"d\" type=\"application/json\"]"))
        assertTrue(report.contains("artistsJson=Art"))
    }
}
