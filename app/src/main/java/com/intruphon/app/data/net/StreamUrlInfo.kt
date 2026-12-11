package com.intruphon.app.data.net

import java.net.URI

/**
 * TEMPORARY (diagnostic, with HttpLog): a readable summary of a stream address for the log, without the values that work as keys.
 * Plain facts (client `c`, `itag`, `mime`, `source`, `expire`...) are shown with their value; every other parameter (signatures, the
 * `pot` token, the IP, the throttling `n`...) shows only that it is present and how long it is. `expire` also says how long
 * from [nowSec] it ends, so an expired address can be told at a glance.
 */
fun describeStreamUrl(url: String, nowSec: Long): String {
    val uri = runCatching { URI(url) }.getOrNull() ?: return "unreadable address (${url.length} chars)"
    val params = (uri.rawQuery ?: "").split('&').filter { it.isNotEmpty() }.map {
        val eq = it.indexOf('=')
        if (eq < 0) it to "" else it.substring(0, eq) to it.substring(eq + 1)
    }
    val parts = params.map { (key, value) ->
        when {
            key == "expire" -> value.toLongOrNull()?.let { "expire=$value (${if (it >= nowSec) "in ${it - nowSec}s" else "${nowSec - it}s ago"})" } ?: "expire=$value"
            key in SHOWN -> "$key=$value"
            else -> "$key=<${value.length}>"
        }
    }
    return "${uri.host}${uri.rawPath ?: ""} ?" + parts.joinToString("&") + " | has pot=${params.any { it.first == "pot" }}"
}

private val SHOWN = setOf(
    "c", "itag", "mime", "source", "ratebypass", "clen", "dur", "sparams", "gir", "requiressl", "txp", "xtags", "mt", "mv", "mm", "mn", "ms", "pl", "spc", "vprv", "svpuc", "fvip", "ei_len",
)
