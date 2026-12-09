package com.intruphon.app.data.media

/** What is known about a Spotify song before it is looked up on YouTube. [artist] and [coverUrl] can be missing. */
data class SpotifyTrack(val title: String, val artist: String?, val coverUrl: String?)

/** Reads a song's name, artist and cover from the `<meta>` tags in the head of its public open.spotify.com page. */
object SpotifyPage {
    private val META = Regex("""<meta\s[^>]*>""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos);""")

    /** Every `<meta>` tag by its `property` or `name` (lower case) and its text with the HTML entities decoded; the first one wins. */
    fun metas(html: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (tag in META.findAll(html)) {
            val attrs = ATTR.findAll(tag.value).associate { it.groupValues[1].lowercase() to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }
            val key = (attrs["property"] ?: attrs["name"])?.lowercase() ?: continue
            val content = attrs["content"] ?: continue
            out.putIfAbsent(key, unescape(content))
        }
        return out
    }

    /** The song in the page, or null when there is no title. The artist comes from the musician tag, else from the first part of "Artist · Title · Song · Year". */
    fun parse(html: String): SpotifyTrack? {
        val m = metas(html)
        val title = m["og:title"]?.trim()?.ifEmpty { null } ?: return null
        val parts = m["og:description"]?.split(" · ")
        val artist = (m["music:musician_description"] ?: parts?.takeIf { it.size >= 3 }?.first())?.trim()?.ifEmpty { null }
        return SpotifyTrack(title, artist, m["og:image"]?.trim()?.ifEmpty { null })
    }

    /** The searches to try, best first: "artist title", then the title alone. */
    fun queries(track: SpotifyTrack): List<String> {
        fun tidy(s: String) = s.trim().replace(Regex("""\s+"""), " ").take(200).trim()
        return listOfNotNull(track.artist?.let { tidy("$it ${track.title}") }, tidy(track.title)).filter { it.isNotEmpty() }.distinct()
    }

    private fun unescape(s: String): String = ENTITY.replace(s) { match ->
        when (val e = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> runCatching {
                val cp = if (e.startsWith("#x")) e.drop(2).toInt(16) else e.drop(1).toInt()
                String(Character.toChars(cp))
            }.getOrDefault(match.value)
        }
    }
}
