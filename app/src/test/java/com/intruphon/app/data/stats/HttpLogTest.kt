package com.intruphon.app.data.stats

import org.junit.Assert.assertTrue
import org.junit.Test

class HttpLogTest {
    @Test fun textKeepsStageStatusAndDetail() {
        val text = httpText(listOf(HttpEntry(0L, "Song", "M4A 128 kbps", "first attempt", 403, "answer: h2 403")))
        assertTrue(text.contains("Song (M4A 128 kbps)"))
        assertTrue(text.contains("first attempt HTTP 403"))
        assertTrue(text.contains("answer: h2 403"))
    }
}
