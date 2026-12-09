package com.intruphon.app.data.media

/** What the embed page of a track says about it; every part can be missing. [durationMs] is the length of the song. */
data class EmbedInfo(val title: String?, val artist: String?, val durationMs: Long? = null, val year: Int? = null, val coverUrl: String? = null)

/**
 * Reads the embed page Spotify offers for putting a track on other sites (`open.spotify.com/embed/track/<id>`, the address
 * its oEmbed answer calls `iframe_url`). Where the artist is written there was only seen through a summarizing tool, so
 * three places are tried in turn: the page's data (`"artists":[{"name":...}]`), the links to `/artist/...`, and the end of
 * the page title ("Title - Artist | Spotify").
 */
object SpotifyEmbed {
    private val TITLE = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ARTIST_LINK = Regex("""<a\s[^>]*href="[^"]*/artist/[A-Za-z0-9]+[^"]*"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HEADING = Regex("""<h[1-3][^>]*>(.*?)</h[1-3]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SCRIPT = Regex("""<script([^>]*)>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAGS = Regex("""<[^>]*>""")
    private val JSON_NAME = Regex(""""name"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val DURATION = Regex(""""duration"\s*:\s*(\d{4,9})""")
    private val YEAR = Regex(""""releaseDate"\s*:\s*\{\s*"isoString"\s*:\s*"(\d{4})""")
    private val IMAGE = Regex(""""url"\s*:\s*"([^"]+)"\s*,\s*"maxHeight"\s*:\s*(\d+)""")
    private val SECRET = Regex(""""(accessToken|refreshToken|token)"\s*:\s*"[^"]*"""")
    private val JSON_ESCAPE = Regex("""\\(u[0-9a-fA-F]{4}|.)""")

    private fun text(html: String) = SpotifyPage.unescape(html.replace(TAGS, "")).trim().replace(Regex("""\s+"""), " ")

    /** The page title with the tags and entities taken out, or null. */
    fun titleOf(html: String): String? = TITLE.find(html)?.groupValues?.get(1)?.let { text(it) }?.ifEmpty { null }

    /** "Title - Artist | Spotify" cut at its last " - " (a title can hold " - " itself); both null when it does not look like that. */
    fun splitTitle(pageTitle: String): EmbedInfo {
        val core = pageTitle.removeSuffix("| Spotify").trim()
        val cut = core.lastIndexOf(" - ")
        if (cut <= 0 || cut + 3 >= core.length) return EmbedInfo(null, null)
        return EmbedInfo(core.substring(0, cut).trim(), core.substring(cut + 3).trim())
    }

    /** Names from the first `"artists":[...]` list in the page's data, joined with ", "; null when there is none. */
    fun artistsFromJson(html: String): String? {
        val start = html.indexOf("\"artists\"")
        if (start < 0) return null
        val open = html.indexOf('[', start)
        if (open < 0 || open - start > 20) return null
        val window = html.substring(open, minOf(html.length, open + 4000))
        // The first list ends where its brackets balance, outside the strings.
        var depth = 0
        var inString = false
        var end = window.length
        var i = 0
        while (i < window.length) {
            val c = window[i]
            if (inString) { if (c == '\\') i++ else if (c == '"') inString = false }
            else if (c == '"') inString = true
            else if (c == '[') depth++
            else if (c == ']') { depth--; if (depth == 0) { end = i; break } }
            i++
        }
        val names = JSON_NAME.findAll(window.substring(0, end)).map { unJson(it.groupValues[1]).trim() }.filter { it.isNotEmpty() }.distinct().toList()
        return names.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    /** The text of every link to an artist page, joined with ", "; null when there is none. */
    fun artistsFromLinks(html: String): String? =
        ARTIST_LINK.findAll(html).map { text(it.groupValues[1]) }.filter { it.isNotEmpty() }.distinct().toList().takeIf { it.isNotEmpty() }?.joinToString(", ")

    fun parse(html: String): EmbedInfo {
        val fromTitle = titleOf(html)?.let { splitTitle(it) } ?: EmbedInfo(null, null)
        val artist = artistsFromJson(html) ?: artistsFromLinks(html) ?: fromTitle.artist
        val year = YEAR.find(html)?.groupValues?.get(1)?.toIntOrNull()
        // The data lists the cover in several sizes; the biggest one is the one worth putting in a file.
        val cover = IMAGE.findAll(html).maxByOrNull { it.groupValues[2].toIntOrNull() ?: 0 }?.groupValues?.get(1)?.replace("\\u002F", "/")
        return EmbedInfo(fromTitle.title, artist, DURATION.find(html)?.groupValues?.get(1)?.toLongOrNull(), year, cover)
    }

    /**
     * TEMPORARY (for the diagnostic log): what the page holds that could name the artist: size, title, meta tags, headings, artist
     * links, every inline script (start of it) and the text around the first `"artists"`. Cut to [MAX] characters.
     */
    fun report(page: String): String {
        // The page carries an anonymous access token for its own player; it must not end up in a log that gets shared.
        val html = SECRET.replace(page) { "\"${it.groupValues[1]}\":\"REDACTED\"" }
        val out = StringBuilder()
        out.append("length=").append(html.length).append('\n')
        out.append("title=").append(titleOf(html)).append('\n')
        out.append("metas=").append(SpotifyPage.metas(html)).append('\n')
        out.append("headings=").append(HEADING.findAll(html).map { text(it.groupValues[1]) }.filter { it.isNotEmpty() }.toList()).append('\n')
        out.append("artistLinks=").append(artistsFromLinks(html)).append('\n')
        out.append("artistsJson=").append(artistsFromJson(html)).append(" durationMs=").append(DURATION.find(html)?.groupValues?.get(1)).append('\n')
        val at = html.indexOf("\"artists\"")
        if (at >= 0) out.append("aroundArtists=").append(html.substring(maxOf(0, at - 200), minOf(html.length, at + 800))).append('\n')
        for (script in SCRIPT.findAll(html)) {
            val body = script.groupValues[2].trim()
            if (body.isEmpty()) continue
            out.append("script[").append(script.groupValues[1].trim()).append("] len=").append(body.length).append(": ").append(body.take(SCRIPT_HEAD)).append('\n')
            if (out.length > MAX) break
        }
        return out.take(MAX).toString()
    }

    private const val SCRIPT_HEAD = 3000
    private const val MAX = 20000

    private fun unJson(s: String): String = JSON_ESCAPE.replace(s) { m ->
        val e = m.groupValues[1]
        when {
            e.length == 5 && e[0] == 'u' -> e.substring(1).toInt(16).toChar().toString()
            e == "n" || e == "t" || e == "r" -> " "
            else -> e
        }
    }
}
