package com.yahpz.responder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CrashPropertiesTest {
    private val frames = mapOf("frames" to listOf(mapOf("function" to "saveFill", "lineno" to 12)))
    private val sent = crashProperties(
        mapOf(
            "\$app_version" to "0.4.0",
            "\$device_name" to "הטלפון של נועם",
            "email" to "noam@example.com",
            "\$exception_message" to "bad answer: 050-0000000",
            "\$exception_list" to listOf(
                mapOf("type" to "JsonException", "value" to "bad answer: נועם 050-0000000", "stacktrace" to frames),
            ),
        ),
    )

    @Test
    fun keepsTheKindOfErrorAndTheLinesOfCode() {
        assertEquals(
            listOf(mapOf("type" to "JsonException", "stacktrace" to frames, "value" to "")),
            sent["\$exception_list"],
        )
        assertEquals("0.4.0", sent["\$app_version"])
        assertEquals("android", sent["app"])
    }

    @Test
    fun leavesOutMessagesAndEverythingUnknown() {
        listOf("נועם", "050", "example.com").forEach { assertFalse(it, sent.toString().contains(it)) }
    }
}
