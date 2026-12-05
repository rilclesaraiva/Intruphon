package com.intruphon.app.data.media

import android.util.LruCache
import com.intruphon.app.data.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** What YouTube tells about a link in one small request, long before the formats are read: enough to fill the top of the sheet. */
data class LinkPreview(val title: String, val thumbnailUrl: String?)

/**
 * Title and thumbnail of a YouTube link through YouTube's own oEmbed address, a single light request to the same site the
 * link points to. It only makes the format sheet look filled sooner: the formats still come from the extractor, and when
 * this fails (other sites, no network) the sheet simply waits without it.
 */
object LinkPreviews {
    private val HOST = Regex("""^https?://([\w-]+\.)?(youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE)
    private val SHORT = Regex("""youtu\.be/([\w-]{6,})""", RegexOption.IGNORE_CASE)

    private val client = Http.client.newBuilder().callTimeout(6, TimeUnit.SECONDS).build()
    private val cache = LruCache<String, LinkPreview>(60)

    /** The video id of a YouTube watch or short link (also music.youtube.com), or null for anything else. */
    fun videoIdOf(link: String): String? =
        if (!HOST.containsMatchIn(link)) null else SearchMerge.videoId(link) ?: SHORT.find(link)?.groupValues?.get(1)

    /** The preview if it was already fetched, so the sheet can show it on its first frame. */
    fun peek(link: String): LinkPreview? = videoIdOf(link)?.let { cache.get(it) }

    /** Null when the link is not a YouTube video or the request fails; never throws. Call from a coroutine. */
    suspend fun load(link: String): LinkPreview? {
        val id = videoIdOf(link) ?: return null
        cache.get(id)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
                    .addQueryParameter("format", "json")
                    .addQueryParameter("url", "https://www.youtube.com/watch?v=$id")
                    .build()
                val request = Request.Builder().url(url).header("User-Agent", Http.USER_AGENT).build()
                val body = client.newCall(request).execute().use { if (it.isSuccessful) it.body?.string() else null } ?: return@runCatching null
                val json = JSONObject(body)
                val title = json.optString("title").takeIf { it.isNotBlank() } ?: return@runCatching null
                LinkPreview(title, json.optString("thumbnail_url").takeIf { it.isNotBlank() })
            }.getOrNull()?.also { cache.put(id, it) }
        }
    }
}
