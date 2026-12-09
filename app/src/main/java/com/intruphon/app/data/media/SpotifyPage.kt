package com.intruphon.app.data.media

/** What is known about a Spotify song before it is looked up on YouTube. [artist] (several joined with ", ") and [coverUrl] can be missing. */
data class SpotifyTrack(val title: String, val artist: String?, val coverUrl: String?, val durationSeconds: Long? = null, val year: Int? = null)

/** A search result chosen for a song; [exact] means its artist and its length both fit. */
data class Pick(val hit: SearchHit, val exact: Boolean)

/** Helpers for turning what Spotify says about a song into a YouTube search. */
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

    /** The searches to try, best first: "artist title", then the title alone. */
    fun queries(track: SpotifyTrack): List<String> {
        fun tidy(s: String) = s.trim().replace(Regex("""\s+"""), " ").take(200).trim()
        return listOfNotNull(track.artist?.let { tidy("$it ${track.title}") }, tidy(track.title)).filter { it.isNotEmpty() }.distinct()
    }

    fun unescape(s: String): String = ENTITY.replace(s) { match ->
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

    private fun plain(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")

    /** True when a result's artist (or channel) name holds one of the song's artists, ignoring case, accents and punctuation. */
    fun sameArtist(resultArtist: String?, spotifyArtists: String?): Boolean {
        val have = resultArtist?.let { plain(it) }?.takeIf { it.isNotEmpty() } ?: return false
        return spotifyArtists.orEmpty().split(", ").map { plain(it) }.filter { it.isNotEmpty() }.any { have.contains(it) }
    }

    /**
     * The tags of a file downloaded from a Spotify link: Spotify's title, artist, release year and cover instead of the ones of the
     * YouTube video that was found (a long upload title, the upload year, a video frame). The embed does not name the album, so the
     * album is the title, as for any song without one. What Spotify did not say stays as the video had it.
     */
    fun applyTags(info: MediaInfo, track: SpotifyTrack): MediaInfo = info.copy(
        metadata = info.metadata.copy(
            title = track.title,
            artist = track.artist ?: info.metadata.artist,
            album = track.title,
            year = track.year ?: info.metadata.year,
            coverUrl = track.coverUrl ?: info.metadata.coverUrl,
        ),
    )

    /** How far the length of a result may differ from the song's and still count as the same recording, in seconds. */
    const val DURATION_SLACK = 7L

    /**
     * The first result by one of the song's artists whose length also fits ([Pick.exact]); else the first by the artist alone;
     * else null (the caller then keeps its first result). A length of 0 (unknown) never fits.
     */
    fun pickMatch(hits: List<SearchHit>, spotifyArtists: String?, durationSeconds: Long?): Pick? {
        if (spotifyArtists.isNullOrBlank()) return null
        val byArtist = hits.filter { sameArtist(it.entry.artist, spotifyArtists) }
        val exact = durationSeconds?.let { d -> byArtist.firstOrNull { it.entry.durationSeconds > 0 && kotlin.math.abs(it.entry.durationSeconds - d) <= DURATION_SLACK } }
        return exact?.let { Pick(it, true) } ?: byArtist.firstOrNull()?.let { Pick(it, false) }
    }
}
