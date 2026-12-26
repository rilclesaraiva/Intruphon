package com.intruphon.app.data.net

import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

/**
 * The User-Agent to download a stream address with. YouTube makes each address for one of its own clients (the `c=` part of the
 * address) and the extractor itself fetches them with that client's User-Agent, so the download does the same; any other
 * address keeps the app's own.
 */
object StreamUserAgent {
    fun forUrl(url: String): String = when {
        url.contains("&c=VISIONOS") -> YoutubeParsingHelper.getVisionOsUserAgent(null)
        url.contains("&c=ANDROID") -> YoutubeParsingHelper.getAndroidUserAgent(null)
        url.contains("&c=IOS") -> YoutubeParsingHelper.getIosUserAgent(null)
        else -> Http.USER_AGENT
    }
}
