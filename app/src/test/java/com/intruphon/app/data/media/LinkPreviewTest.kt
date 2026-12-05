package com.intruphon.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkPreviewTest {
    @Test fun watchLink() = assertEquals("dQw4w9WgXcQ", LinkPreviews.videoIdOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=5"))
    @Test fun musicLink() = assertEquals("dQw4w9WgXcQ", LinkPreviews.videoIdOf("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
    @Test fun shortLink() = assertEquals("dQw4w9WgXcQ", LinkPreviews.videoIdOf("https://youtu.be/dQw4w9WgXcQ?si=abc"))
    @Test fun otherSitesHaveNoPreview() = assertNull(LinkPreviews.videoIdOf("https://example.com/watch?v=dQw4w9WgXcQ"))
    @Test fun aChannelLinkHasNoPreview() = assertNull(LinkPreviews.videoIdOf("https://www.youtube.com/@someone"))
}
