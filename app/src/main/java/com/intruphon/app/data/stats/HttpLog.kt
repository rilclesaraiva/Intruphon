package com.intruphon.app.data.stats

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * TEMPORARY diagnostic (remove before a public release): every HTTP 403 of a download, with what the server answered, to find out why.
 * [stage] says which try it was ("first attempt", "re-read", "second attempt"), [code] is the HTTP status (0 when there is none) and
 * [detail] holds the request and answer facts (see HttpFileDownloader.failureDetail).
 */
data class HttpEntry(val timeMs: Long, val title: String, val format: String, val stage: String, val code: Int, val detail: String)

fun httpText(entries: List<HttpEntry>): String =
    entries.joinToString("\n\n") { "${java.time.Instant.ofEpochMilli(it.timeMs)}\n${it.title} (${it.format})\n${it.stage} HTTP ${it.code}\n${it.detail}" }

object HttpLog {
    private const val FILE = "http_log.jsonl"
    private const val MAX_LINES = 60

    @Synchronized
    fun add(context: Context, entry: HttpEntry) {
        Log.i("IntruphonHttp", "${entry.stage} HTTP ${entry.code} ${entry.title}: ${entry.detail}")
        runCatching {
            val file = File(context.filesDir, FILE)
            val json = JSONObject().put("t", entry.timeMs).put("n", entry.title).put("f", entry.format).put("s", entry.stage).put("c", entry.code).put("d", entry.detail)
            val lines = (if (file.exists()) file.readLines() else emptyList()) + json.toString()
            file.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
        }
    }

    @Synchronized
    fun all(context: Context): List<HttpEntry> {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { line ->
            runCatching { JSONObject(line).let { HttpEntry(it.getLong("t"), it.getString("n"), it.getString("f"), it.getString("s"), it.getInt("c"), it.getString("d")) } }.getOrNull()
        }
    }

    @Synchronized
    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
