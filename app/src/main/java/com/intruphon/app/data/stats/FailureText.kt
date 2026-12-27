package com.intruphon.app.data.stats

/**
 * TEMPORARY (diagnostic, with HttpLog): the exact reason of a failure as text: the exception and each cause below it
 * (class and message, cut to a sane length), then the first lines of where it happened.
 */
fun failureText(error: Throwable, maxMessage: Int = 600): String {
    val chain = generateSequence(error) { it.cause?.takeIf { cause -> cause !== it } }.take(5).toList()
    val lines = chain.mapIndexed { i, e ->
        val message = (e.message ?: "(no message)").replace(Regex("""\s+"""), " ").trim().take(maxMessage)
        (if (i == 0) "" else "caused by ") + e.javaClass.name + ": " + message
    }
    val where = error.stackTrace.take(4).joinToString("\n") { "  at $it" }
    return (lines + where).filter { it.isNotEmpty() }.joinToString("\n")
}
