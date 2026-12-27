package com.intruphon.app.data.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FailureTextTest {
    @Test fun showsTheErrorAndItsCauses() {
        val text = failureText(IllegalStateException("outer  failed", java.io.IOException("inner")))
        val lines = text.lines()
        assertEquals("java.lang.IllegalStateException: outer failed", lines[0])
        assertEquals("caused by java.io.IOException: inner", lines[1])
        assertTrue(lines.any { it.trimStart().startsWith("at ") })
    }

    @Test fun missingMessageAndLongMessageAreHandled() {
        assertTrue(failureText(RuntimeException()).startsWith("java.lang.RuntimeException: (no message)"))
        assertTrue(failureText(RuntimeException("x".repeat(2000)), maxMessage = 50).lines()[0].length < 100)
    }
}
