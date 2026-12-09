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
    /** [url] is the YouTube link of the best match for the song. */
    data class Found(val url: String) : SpotifyResolve
    data class Failed(val reason: FailReason) : SpotifyResolve
}

/**
 * A Spotify track link only says which song it is. The app never touches Spotify audio: it reads the song's name and artist
 * from the public page of the track (and, if that fails, from Spotify's public oEmbed address; no account, no key), searches
 * them on YouTube Music like the Search page does, and hands the first match to the usual format sheet.
 */
object SpotifyLinks {
    private val TRACK = Regex("""^https?://open\.spotify\.com/(intl-[\w-]+/)?track/([A-Za-z0-9]{10,30})""", RegexOption.IGNORE_CASE)
    private const val HEAD_BYTES = 96L * 1024

    private val client = Http.client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

    /** The track id of an open.spotify.com track link, or null for anything else (albums and playlists are not handled yet). */
    fun trackId(link: String): String? = TRACK.find(link)?.groupValues?.get(2)

    fun isTrack(link: String): Boolean = trackId(link) != null

    /** Name, artist and cover of the song, or null when Spotify cannot be read. Never throws. */
    suspend fun lookup(context: Context, link: String): SpotifyTrack? {
        val id = trackId(link) ?: return null
        return readPage(context, id) ?: readOEmbed(context, id)
    }

    /** Finds the song on YouTube: songs first, then plain videos, "artist title" first, then the title alone. Never throws. */
    suspend fun find(track: SpotifyTrack): SpotifyResolve {
        for (query in SpotifyPage.queries(track)) {
            for (filter in listOf(SearchFilter.SONGS, SearchFilter.VIDEOS)) {
                when (val r = MediaRepository.search(query, filter)) {
                    is SearchResult.Ready -> r.hits.firstOrNull()?.let { return SpotifyResolve.Found(it.entry.url) }
                    SearchResult.Empty -> Unit
                    is SearchResult.Failed -> return SpotifyResolve.Failed(r.reason)
                }
            }
        }
        return SpotifyResolve.Failed(FailReason.NO_FORMATS)
    }

    /** TEMPORARY: what was read from the page goes to [SpotifyLog]; when nothing could be parsed, the start of the page too. */
    private suspend fun readPage(context: Context, id: String): SpotifyTrack? = withContext(Dispatchers.IO) {
        val link = "https://open.spotify.com/track/$id"
        var code = -1
        var head = ""
        try {
            val request = Request.Builder().url(link).header("User-Agent", Http.USER_AGENT).header("Accept-Language", "en").build()
            client.newCall(request).execute().use { response ->
                code = response.code
                head = response.peekBody(HEAD_BYTES).string()
            }
        } catch (e: IOException) {
            head = "IOException: ${e.message}"
        }
        val track = if (code in 200..299) SpotifyPage.parse(head) else null
        val seen = SpotifyPage.metas(head).filterKeys { it.startsWith("og:") || it.startsWith("music:") }
        SpotifyLog.add(context, SpotifyEntry(System.currentTimeMillis(), "$link (page)", code, if (track != null) seen.toString() else "NOT PARSED ${head.take(1500)}"))
        track
    }

    private suspend fun readOEmbed(context: Context, id: String): SpotifyTrack? = withContext(Dispatchers.IO) {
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
        SpotifyLog.add(context, SpotifyEntry(System.currentTimeMillis(), "https://open.spotify.com/track/$id (oembed)", code, body))
        if (code !in 200..299) return@withContext null
        runCatching {
            val json = JSONObject(body)
            val title = json.optString("title").trim().ifEmpty { null } ?: return@runCatching null
            SpotifyTrack(title, null, json.optString("thumbnail_url").ifBlank { null })
        }.getOrNull()
    }
}
