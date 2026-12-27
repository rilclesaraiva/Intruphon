package com.intruphon.app.data.media

import com.intruphon.app.data.net.OkHttpDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Reads a link with NewPipeExtractor and turns it into plain download options.
 * Only qualities the source really has are offered: one audio entry per available bitrate and one
 * video entry per available resolution.
 */
object MediaRepository {
    private var initialized = false

    /** TEMPORARY (diagnostic, with HttpLog): receives the link and the exact reason whenever reading a link fails. Set by the app class. */
    @Volatile var failureSink: ((link: String, reason: String) -> Unit)? = null

    private fun reportFailure(link: String, reason: String) {
        runCatching { failureSink?.invoke(link, reason) }
    }

    @Synchronized
    private fun ensureInit() {
        if (!initialized) {
            NewPipe.init(OkHttpDownloader())
            initialized = true
        }
    }

    // A link read a moment ago (for example while checking a playlist) is not read again when it is downloaded.
    private const val CACHE_MS = 10 * 60 * 1000L
    private val cache = android.util.LruCache<String, Pair<Long, LoadResult.Ready>>(150)

    /** TEMPORARY (diagnostic, see LoadLog): phases of the last real read; null when the last load came from the cache. */
    class LoadTiming(val initMs: Long, val fetchMs: Long, val extractMs: Long, val buildMs: Long)
    @Volatile var lastTiming: LoadTiming? = null

    suspend fun load(link: String): LoadResult {
        cache.get(link)?.let { (at, ready) -> if (System.currentTimeMillis() - at < CACHE_MS) { lastTiming = null; return ready } }
        val result = read(link)
        if (result is LoadResult.Ready) cache.put(link, System.currentTimeMillis() to result)
        return result
    }

    /** Drops the saved read of [link], so the next load reads it from the site (used when its stream addresses were refused). */
    fun forget(link: String) {
        cache.remove(link)
    }

    /** Reads the link again from the site, ignoring (and replacing) the saved read. */
    suspend fun reload(link: String): LoadResult {
        cache.remove(link)
        return load(link)
    }

    private suspend fun read(link: String): LoadResult = withContext(Dispatchers.IO) {
        try {
            val t0 = android.os.SystemClock.elapsedRealtime()
            ensureInit()
            val t1 = android.os.SystemClock.elapsedRealtime()
            // TEMPORARY split of the extractor's time: fetching the pages, then reading what it fetched.
            val extractor = NewPipe.getServiceByUrl(link).getStreamExtractor(link)
            extractor.fetchPage()
            val tFetch = android.os.SystemClock.elapsedRealtime()
            val info = StreamInfo.getInfo(extractor)
            val t2 = android.os.SystemClock.elapsedRealtime()
            val audio = usableAudio(info.audioStreams)
            val options = audioOptions(audio) + mp3Options(audio, info.duration) + videoOptions(info.videoStreams, info.videoOnlyStreams, audio)
            val metadata = buildTrackMetadata(
                rawTitle = info.name,
                uploader = info.uploaderName,
                description = info.description?.content,
                uploadYear = info.uploadDate?.offsetDateTime()?.year,
                sourceUrl = link,
                coverUrl = info.thumbnails.maxByOrNull { maxOf(it.height, 0) * maxOf(it.width, 0) }?.url,
            )
            lastTiming = LoadTiming(t1 - t0, tFetch - t1, t2 - tFetch, android.os.SystemClock.elapsedRealtime() - t2)
            if (options.isEmpty()) {
                reportFailure(link, "no formats: ${info.audioStreams.size} audio, ${info.videoStreams.size} video, ${info.videoOnlyStreams.size} video-only streams (${info.streamType})")
                LoadResult.Failed(FailReason.NO_FORMATS)
            } else LoadResult.Ready(MediaInfo(info.name, metadata, options))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            reportFailure(link, "network\n" + com.intruphon.app.data.stats.failureText(e))
            LoadResult.Failed(FailReason.NETWORK)
        } catch (e: AgeRestrictedContentException) {
            reportFailure(link, "age restricted\n" + com.intruphon.app.data.stats.failureText(e))
            LoadResult.Failed(FailReason.AGE_RESTRICTED)
        } catch (e: ExtractionException) {
            reportFailure(link, "unreadable (extractor)\n" + com.intruphon.app.data.stats.failureText(e))
            LoadResult.Failed(FailReason.UNREADABLE)
        } catch (e: Exception) {
            reportFailure(link, "unreadable (other)\n" + com.intruphon.app.data.stats.failureText(e))
            LoadResult.Failed(FailReason.UNREADABLE)
        }
    }

    private const val MAX_PLAYLIST = 1000

    /** Reads every page of a playlist link and lists its items. Each item is read in full only when it is downloaded. */
    suspend fun loadPlaylist(link: String): PlaylistResult = withContext(Dispatchers.IO) {
        try {
            ensureInit()
            val service = NewPipe.getServiceByUrl(link)
            val info = PlaylistInfo.getInfo(service, link)
            val items = ArrayList<StreamInfoItem>(info.relatedItems)
            var page = if (info.hasNextPage()) info.nextPage else null
            while (page != null && items.size < MAX_PLAYLIST) {
                val more = PlaylistInfo.getMoreItems(service, link, page)
                items.addAll(more.items)
                page = if (more.hasNextPage()) more.nextPage else null
            }
            val entries = items.filter { it.url.isNotEmpty() }.map(::entryOf)
            if (entries.isEmpty()) PlaylistResult.Failed(FailReason.UNREADABLE)
            else PlaylistResult.Ready(PlaylistData(info.name, entries))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            PlaylistResult.Failed(FailReason.NETWORK)
        } catch (e: Exception) {
            PlaylistResult.Failed(FailReason.UNREADABLE)
        }
    }

    private fun entryOf(item: StreamInfoItem) = PlaylistEntry(
        url = item.url,
        title = item.name,
        artist = item.uploaderName?.takeIf { name -> name.isNotBlank() },
        durationSeconds = item.duration,
        thumbnailUrl = item.thumbnails.maxByOrNull { image -> maxOf(image.height, 0) * maxOf(image.width, 0) }?.url,
    )

    /**
     * Searches YouTube by name (first page of results). [SearchFilter.VIDEOS] lists videos, [SearchFilter.SONGS] the
     * songs of YouTube Music. Each result is read in full only when the person picks it for download.
     */
    /** Similar searches YouTube offers for what is being typed; empty when it cannot be reached (they are only a help). */
    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        try {
            ensureInit()
            ServiceList.YouTube.suggestionExtractor.suggestionList(query).filter { it.isNotBlank() }.distinct().take(10)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private sealed interface SearchPage {
        data class Items(val list: List<PlaylistEntry>) : SearchPage
        data class Error(val reason: FailReason) : SearchPage
    }

    // One request to YouTube's search: [music] picks the songs filter, otherwise the videos one. Blocking: call off the main thread.
    private fun searchPage(query: String, music: Boolean): SearchPage = try {
        val contentFilter = if (music) YoutubeSearchQueryHandlerFactory.MUSIC_SONGS else YoutubeSearchQueryHandlerFactory.VIDEOS
        val extractor = ServiceList.YouTube.getSearchExtractor(query, listOf(contentFilter), "")
        extractor.fetchPage()
        SearchPage.Items(extractor.initialPage.items.filterIsInstance<StreamInfoItem>().filter { it.url.isNotEmpty() }.map(::entryOf))
    } catch (e: IOException) {
        SearchPage.Error(FailReason.NETWORK)
    } catch (e: Exception) {
        SearchPage.Error(FailReason.UNREADABLE)
    }

    /** First page of results. "All" asks for videos and songs together and mixes them; if only one of them answers, that one is shown. */
    suspend fun search(query: String, filter: SearchFilter): SearchResult = withContext(Dispatchers.IO) {
        try {
            ensureInit()
            val parts = when (filter) {
                SearchFilter.ALL -> listOf(false, true)
                SearchFilter.VIDEOS -> listOf(false)
                SearchFilter.SONGS -> listOf(true)
            }
            val pages = coroutineScope { parts.map { music -> async { searchPage(query, music) } }.awaitAll() }
            val byPart = parts.zip(pages).toMap()
            val videos = (byPart[false] as? SearchPage.Items)?.list.orEmpty()
            val songs = (byPart[true] as? SearchPage.Items)?.list.orEmpty()
            val hits = SearchMerge.merge(videos, songs)
            val error = pages.filterIsInstance<SearchPage.Error>().firstOrNull()
            when {
                hits.isNotEmpty() -> SearchResult.Ready(hits)
                error != null -> SearchResult.Failed(error.reason)
                else -> SearchResult.Empty
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SearchResult.Failed(FailReason.NETWORK)
        } catch (e: Exception) {
            SearchResult.Failed(FailReason.UNREADABLE)
        }
    }

    // Only plain HTTP files are handled (no DASH/HLS manifests), and only the original audio track.
    private fun usableAudio(streams: List<AudioStream>): List<AudioStream> =
        streams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.format != null &&
                (it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL)
        }

    private fun audioSize(s: AudioStream): Long? = s.itagItem?.contentLength?.takeIf { it > 0 }
    private fun videoSize(s: VideoStream): Long? = s.itagItem?.contentLength?.takeIf { it > 0 }

    private fun audioOptions(audio: List<AudioStream>): List<DownloadOption> {
        val m4a = audio.filter { it.format!!.suffix == "m4a" }
        if (m4a.isEmpty()) {
            // No M4A on this site: offer the best file as it is.
            val best = audio.maxByOrNull { it.averageBitrate } ?: return emptyList()
            val format = best.format!!
            return listOf(
                DownloadOption(
                    id = "a-${best.id}", kind = Kind.AUDIO, format = format.suffix.uppercase(),
                    quality = bitrateLabel(best.averageBitrate), extension = format.suffix,
                    mimeType = format.mimeType, sizeBytes = audioSize(best), plan = Plan.Direct(best.content),
                ),
            )
        }
        return m4a
            .groupBy { it.averageBitrate }
            .values
            .map { group -> group.first() }
            .sortedByDescending { it.averageBitrate }
            .map { s ->
                DownloadOption(
                    id = "a-${s.id}", kind = Kind.AUDIO, format = "M4A", quality = bitrateLabel(s.averageBitrate),
                    extension = "m4a", mimeType = "audio/mp4", sizeBytes = audioSize(s), plan = Plan.AudioM4a(s.content),
                )
            }
    }

    // MP3 is made from the best audio the site has, and no MP3 bitrate is offered above that source's own bitrate.
    private fun mp3Options(audio: List<AudioStream>, durationSeconds: Long): List<DownloadOption> {
        val source = audio.filter { it.format!!.suffix == "m4a" }.maxByOrNull { it.averageBitrate }
            ?: audio.maxByOrNull { it.averageBitrate }
            ?: return emptyList()
        val cap = if (source.averageBitrate > 0) source.averageBitrate else 128
        val steps = listOf(64, 96, 128, 160, 192, 256, 320).filter { it <= cap }.ifEmpty { listOf(32) }
        return steps.sortedDescending().map { kbps ->
            DownloadOption(
                id = "mp3-$kbps", kind = Kind.AUDIO, format = "MP3", quality = "$kbps kbps", extension = "mp3",
                mimeType = "audio/mpeg", sizeBytes = durationSeconds.takeIf { it > 0 }?.let { it * kbps * 125 },
                plan = Plan.AudioMp3(source.content, kbps),
            )
        }
    }

    private fun bitrateLabel(kbps: Int) = if (kbps > 0) "$kbps kbps" else ""

    private fun videoOptions(muxed: List<VideoStream>, videoOnly: List<VideoStream>, audio: List<AudioStream>): List<DownloadOption> {
        val ready = muxed.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.format != null && !it.isVideoOnly }
        val only = videoOnly.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.format != null }
        val bestM4a = audio.filter { it.format!!.suffix == "m4a" }.maxByOrNull { it.averageBitrate }
        val bestWebm = audio.filter { it.format!!.suffix == "webm" }.maxByOrNull { it.averageBitrate }

        val heights = (ready.map { it.height } + only.map { it.height }).filter { it > 0 }.distinct().sortedDescending()
        return heights.mapNotNull { h ->
            // 1. A ready file with sound is the most reliable, so it comes first.
            ready.filter { it.height == h }.firstOrNull()?.let { s ->
                val format = s.format!!
                return@mapNotNull DownloadOption(
                    id = "v-${s.id}", kind = Kind.VIDEO, format = format.suffix.uppercase(), quality = qualityLabel(h, s.fps),
                    extension = format.suffix, mimeType = format.mimeType, sizeBytes = videoSize(s), plan = Plan.Direct(s.content),
                )
            }
            // 2. H.264 video + AAC audio joined into an MP4.
            val avc = only.filter { it.height == h && it.format!!.suffix == "mp4" && it.codec?.startsWith("avc1") == true }.maxByOrNull { it.fps }
            if (avc != null && bestM4a != null) {
                return@mapNotNull DownloadOption(
                    id = "v-${avc.id}", kind = Kind.VIDEO, format = "MP4", quality = qualityLabel(h, avc.fps),
                    extension = "mp4", mimeType = "video/mp4", sizeBytes = sum(videoSize(avc), audioSize(bestM4a)),
                    plan = Plan.Mux(avc.content, bestM4a.content, Container.MP4),
                )
            }
            // 3. VP9 video + Opus audio joined into a WebM.
            val vp9 = only.filter { it.height == h && it.format!!.suffix == "webm" && (it.codec?.startsWith("vp9") == true || it.codec?.startsWith("vp09") == true) }.maxByOrNull { it.fps }
            if (vp9 != null && bestWebm != null) {
                return@mapNotNull DownloadOption(
                    id = "v-${vp9.id}", kind = Kind.VIDEO, format = "WEBM", quality = qualityLabel(h, vp9.fps),
                    extension = "webm", mimeType = "video/webm", sizeBytes = sum(videoSize(vp9), audioSize(bestWebm)),
                    plan = Plan.Mux(vp9.content, bestWebm.content, Container.WEBM),
                )
            }
            null
        }
    }

    private fun qualityLabel(height: Int, fps: Int) = if (fps > 30) "${height}p$fps" else "${height}p"

    private fun sum(a: Long?, b: Long?): Long? = if (a != null && b != null) a + b else null
}
