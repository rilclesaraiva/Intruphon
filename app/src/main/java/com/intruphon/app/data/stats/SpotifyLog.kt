package com.intruphon.app.data.stats

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * TEMPORARY diagnostic (remove before a public release): the complete answer of Spotify's oEmbed address for each track
 * link, to see on the device which fields come back (title only, or the artist too, and the thumbnail). [code] is the HTTP
 * status (-1 when there was no answer), [body] the answer exactly as received.
 */
data class SpotifyEntry(val timeMs: Long, val link: String, val code: Int, val body: String)

fun spotifyText(entries: List<SpotifyEntry>): String =
    entries.joinToString("\n\n") { "${java.time.Instant.ofEpochMilli(it.timeMs)}\n${it.link}\nHTTP ${it.code}\n${it.body}" }

object SpotifyLog {
    private const val FILE = "spotify_log.jsonl"
    private const val MAX_LINES = 50

    @Synchronized
    fun add(context: Context, entry: SpotifyEntry) {
        Log.i("IntruphonSpotify", "HTTP ${entry.code} ${entry.body}")
        runCatching {
            val file = File(context.filesDir, FILE)
            val json = JSONObject().put("t", entry.timeMs).put("l", entry.link).put("c", entry.code).put("b", entry.body)
            val lines = (if (file.exists()) file.readLines() else emptyList()) + json.toString()
            file.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
        }
    }

    @Synchronized
    fun all(context: Context): List<SpotifyEntry> {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { line ->
            runCatching { JSONObject(line).let { SpotifyEntry(it.getLong("t"), it.getString("l"), it.getInt("c"), it.getString("b")) } }.getOrNull()
        }
    }

    @Synchronized
    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
