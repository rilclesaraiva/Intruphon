package com.intruphon.app.data.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class LoadLogTest {
    @Test fun csvHasAHeaderAndOneRowPerEntry() {
        val csv = loadCsv(listOf(LoadEntry(0L, "share", 800, 120, 40, 2200, 100, 15, 2500, false, "ok")))
        val lines = csv.lines()
        assertEquals("time_utc,origin,process_age_ms,to_sheet_ms,init_ms,fetch_ms,extract_ms,build_ms,wait_ms,cached,result", lines[0])
        assertEquals("1970-01-01T00:00:00Z,share,800,120,40,2200,100,15,2500,false,ok", lines[1])
    }
}
