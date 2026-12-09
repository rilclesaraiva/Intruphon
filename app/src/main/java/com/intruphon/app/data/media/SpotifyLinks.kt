package com.intruphon.app.data.media

import android.content.Context
import com.intruphon.app.data.net.Http
import com.intruphon.app.data.stats.SpotifyEntry
import com.intruphon.app.data.stats.SpotifyLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
 * A Spotify track link only says which song it is. The app never touches Spotify audio: it reads the song's name and cover from
 * Spotify's public oEmbed address and the artist from the track's public embed page (no account, no key), searches them on YouTube
 * Music like the Search page does, and hands the best match to the usual format sheet.
 */
object SpotifyLinks {
    private val TRACK = Regex("""^https?://open\.spotify\.com/(intl-[\w-]+/)?track/([A-Za-z0-9]{10,30})""", RegexOption.IGNORE_CASE)
    private const val MAX_BYTES = 1024L * 1024

    private val client = Http.client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

    /** The track id of an open.spotify.com track link, or null for anything else (albums and playlists are not handled yet). */
    fun trackId(link: String): String? = TRACK.find(link)?.groupValues?.get(2)

    fun isTrack(link: String): Boolean = trackId(link) != null

    /** Name, artist and cover of the song, or null when Spotify cannot be read. The oEmbed answer and the embed page are read together. Never throws. */
    suspend fun lookup(context: Context, link: String): SpotifyTrack? = coroutineScope {
        val id = trackId(link) ?: return@coroutineScope null
        val embed = async { readEmbed(context, id) }
        val oembed = readOEmbed(context, id)
        val info = embed.await()
        val title = oembed?.title ?: info?.title ?: return@coroutineScope null
        SpotifyTrack(title, info?.artist, info?.coverUrl ?: oembed?.coverUrl, info?.durationMs?.let { it / 1000 }, info?.year)
    }

    /**
     * Finds the song on YouTube: "artist title" first, then the title alone; songs first, then plain videos. The first result by
     * the song's artist and of about its length wins at once, so another artist's version of the same piece is skipped; failing that
     * the first by the artist alone, and with no artist known the first result found. Never throws.
     * TEMPORARY: the candidates and the choice go to [SpotifyLog].
     */
    suspend fun find(context: Context, track: SpotifyTrack): SpotifyResolve {
        val log = StringBuilder("spotify: ${track.artist} | ${track.title} | ${track.durationSeconds}s | ${track.year}\n")
        fun done(resolve: SpotifyResolve, why: String): SpotifyResolve {
            log.append("CHOSEN ($why): ").append(if (resolve is SpotifyResolve.Found) resolve.url else resolve.toString())
            SpotifyLog.add(context, SpotifyEntry(System.currentTimeMillis(), "choice for ${track.title}", 0, log.toString()))
            return resolve
        }
        var sameArtist: String? = null
        var fallback: String? = null
        for (query in SpotifyPage.queries(track)) {
            for (filter in listOf(SearchFilter.SONGS, SearchFilter.VIDEOS)) {
                when (val r = MediaRepository.search(query, filter)) {
                    is SearchResult.Ready -> {
                        log.append("search '").append(query).append("' ").append(filter).append(":\n")
                        r.hits.take(6).forEach { log.append("  ").append(it.entry.artist).append(" | ").append(it.entry.title).append(" | ").append(it.entry.durationSeconds).append("s\n") }
                        SpotifyPage.pickMatch(r.hits, track.artist, track.durationSeconds)?.let {
                            if (it.exact) return done(SpotifyResolve.Found(it.hit.entry.url), "artist and length, $filter '$query'")
                            if (sameArtist == null) sameArtist = it.hit.entry.url
                        }
                        if (fallback == null) fallback = r.hits.firstOrNull()?.entry?.url
                    }
                    SearchResult.Empty -> log.append("search '").append(query).append("' ").append(filter).append(": nothing\n")
                    is SearchResult.Failed -> return (sameArtist ?: fallback)?.let { done(SpotifyResolve.Found(it), "search failed, kept what was found") } ?: done(SpotifyResolve.Failed(r.reason), "search failed")
                }
            }
        }
        sameArtist?.let { return done(SpotifyResolve.Found(it), "artist only, no length fit") }
        fallback?.let { return done(SpotifyResolve.Found(it), "first result, no artist matched") }
        return done(SpotifyResolve.Failed(FailReason.NO_FORMATS), "nothing found")
    }

    /** TEMPORARY: what the embed page holds goes to [SpotifyLog] (see [SpotifyEmbed.report]), whatever was understood. */
    private suspend fun readEmbed(context: Context, id: String): EmbedInfo? = withContext(Dispatchers.IO) {
        val link = "https://open.spotify.com/embed/track/$id"
        var code = -1
        var html = ""
        try {
            val request = Request.Builder().url(link).header("User-Agent", Http.USER_AGENT).header("Accept-Language", "en").build()
            client.newCall(request).execute().use { response ->
                code = response.code
                html = response.peekBody(MAX_BYTES).string()
            }
        } catch (e: IOException) {
            html = "IOException: ${e.message}"
        }
        val info = if (code in 200..299) SpotifyEmbed.parse(html) else null
        val report = if (code in 200..299) SpotifyEmbed.report(html) else html.take(1500)
        SpotifyLog.add(context, SpotifyEntry(System.currentTimeMillis(), "$link (embed)", code, "PARSED $info\n$report"))
        info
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
