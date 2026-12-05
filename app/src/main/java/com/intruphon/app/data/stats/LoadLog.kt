package com.intruphon.app.data.stats

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * TEMPORARY diagnostic (remove before a public release): how long the "Reading the link…" sheet takes, by phase.
 * All times in milliseconds. [origin] is "share" (from the share sheet) or "app". [processAgeMs] is how old the process
 * was when the share arrived (small = it had to start from nothing), -1 for "app". [toSheetMs] is share arrival until the
 * sheet was on screen. [initMs] starts the extractor, [fetchMs] is the extractor downloading the pages of the link, [extractMs] is it reading what it downloaded, [buildMs] turns that
 * into the format list, [waitMs] is sheet on screen until the formats were shown. [cached] means the link was read before.
 */
data class LoadEntry(
    val timeMs: Long,
    val origin: String,
    val processAgeMs: Long,
    val toSheetMs: Long,
    val initMs: Long,
    val fetchMs: Long,
    val extractMs: Long,
    val buildMs: Long,
    val waitMs: Long,
    val cached: Boolean,
    val result: String,
)

fun loadCsv(entries: List<LoadEntry>): String {
    val header = "time_utc,origin,process_age_ms,to_sheet_ms,init_ms,fetch_ms,extract_ms,build_ms,wait_ms,cached,result"
    val rows = entries.map {
        listOf(java.time.Instant.ofEpochMilli(it.timeMs).toString(), it.origin, it.processAgeMs, it.toSheetMs, it.initMs, it.fetchMs, it.extractMs, it.buildMs, it.waitMs, it.cached, it.result)
            .joinToString(",")
    }
    return (listOf(header) + rows).joinToString("\n")
}

object LoadLog {
    private const val FILE = "load_log.jsonl"
    private const val MAX_LINES = 200

    @Volatile private var shareAt = -1L
    @Volatile private var shareProcessAge = -1L

    /** Called when the share arrives: remembers the moment and how old the process was. */
    fun markShare() {
        shareAt = SystemClock.elapsedRealtime()
        shareProcessAge = shareAt - Process.getStartElapsedRealtime()
    }

    /** The share's start (elapsed realtime) and the process age, once; null when the sheet was not opened by a share. */
    fun takeShare(): Pair<Long, Long>? {
        val at = shareAt
        if (at < 0) return null
        val age = shareProcessAge
        shareAt = -1
        return at to age
    }

    @Synchronized
    fun add(context: Context, entry: LoadEntry) {
        Log.i("IntruphonLoad", "${entry.origin} age=${entry.processAgeMs} toSheet=${entry.toSheetMs} init=${entry.initMs} fetch=${entry.fetchMs} extract=${entry.extractMs} build=${entry.buildMs} wait=${entry.waitMs} cached=${entry.cached} ${entry.result}")
        runCatching {
            val file = File(context.filesDir, FILE)
            val json = JSONObject()
                .put("t", entry.timeMs).put("o", entry.origin).put("age", entry.processAgeMs).put("sheet", entry.toSheetMs)
                .put("init", entry.initMs).put("fetch", entry.fetchMs).put("ext", entry.extractMs).put("build", entry.buildMs).put("wait", entry.waitMs)
                .put("cached", entry.cached).put("res", entry.result)
            val lines = (if (file.exists()) file.readLines() else emptyList()) + json.toString()
            file.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
        }
    }

    @Synchronized
    fun all(context: Context): List<LoadEntry> {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { line ->
            runCatching {
                val o = JSONObject(line)
                LoadEntry(o.getLong("t"), o.getString("o"), o.getLong("age"), o.getLong("sheet"), o.getLong("init"), o.optLong("fetch", -1), o.getLong("ext"), o.getLong("build"), o.getLong("wait"), o.getBoolean("cached"), o.getString("res"))
            }.getOrNull()
        }
    }

    @Synchronized
    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
