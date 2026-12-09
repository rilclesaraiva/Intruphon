package com.intruphon.app.data.media

import android.content.Context
import com.intruphon.app.data.net.Http
import com.intruphon.app.data.stats.SpotifyEntry
import com.intruphon.app.data.stats.SpotifyLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface SpotifyResolve {
    /** [url] is the YouTube link of the best match for the song, [title] is what Spotify called it. */
    data class Found(val url: String, val title: String) : SpotifyResolve
    data class Failed(val reason: FailReason) : SpotifyResolve
}

/**
 * A Spotify track link only says which song it is. The app never touches Spotify audio: it reads the song's name from
 * Spotify's public oEmbed address (no account, no key), searches that name on YouTube Music like the Search page does, and
 * hands the first match to the usual format sheet.
 */
object SpotifyLinks {
    private val TRACK = Regex("""^https?://open\.spotify\.com/(intl-[\w-]+/)?track/([A-Za-z0-9]{10,30})""", RegexOption.IGNORE_CASE)
    private const val MAX_QUERY = 200

    private val client = Http.client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

    /** The track id of an open.spotify.com track link, or null for anything else (albums and playlists are not handled yet). */
    fun trackId(link: String): String? = TRACK.find(link)?.groupValues?.get(2)

    fun isTrack(link: String): Boolean = trackId(link) != null

    /** The text to search for, from the title Spotify gives: spaces tidied, cut to a sane length; null when empty. */
    fun queryFromTitle(title: String?): String? =
        title?.trim()?.replace(Regex("""\s+"""), " ")?.take(MAX_QUERY)?.trim()?.ifEmpty { null }

    /** Reads the song name and finds it on YouTube. Never throws. TEMPORARY: the whole oEmbed answer goes to [SpotifyLog]. */
    suspend fun resolve(context: Context, link: String): SpotifyResolve {
        val id = trackId(link) ?: return SpotifyResolve.Failed(FailReason.UNREADABLE)
        val title = readTitle(context, id) ?: return SpotifyResolve.Failed(FailReason.UNREADABLE)
        val query = queryFromTitle(title) ?: return SpotifyResolve.Failed(FailReason.UNREADABLE)
        // Songs first; when YouTube Music has nothing, the plain video search.
        for (filter in listOf(SearchFilter.SONGS, SearchFilter.VIDEOS)) {
            when (val r = MediaRepository.search(query, filter)) {
                is SearchResult.Ready -> r.hits.firstOrNull()?.let { return SpotifyResolve.Found(it.entry.url, title) }
                SearchResult.Empty -> Unit
                is SearchResult.Failed -> return SpotifyResolve.Failed(r.reason)
            }
        }
        return SpotifyResolve.Failed(FailReason.NO_FORMATS)
    }

    private suspend fun readTitle(context: Context, id: String): String? = withContext(Dispatchers.IO) {
        val url = "https://open.spotify.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("url", "https://open.spotify.com/track/$id")
            .build()
        var code = -1
        var body = ""
        try {
            val request = Request.Builder().url(url).header("User-Agent", Http.USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                code = response.code
                body = response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            body = "IOException: ${e.message}"
        }
        SpotifyLog.add(context, SpotifyEntry(System.currentTimeMillis(), "https://open.spotify.com/track/$id", code, body))
        if (code !in 200..299) return@withContext null
        runCatching { JSONObject(body).optString("title") }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}
