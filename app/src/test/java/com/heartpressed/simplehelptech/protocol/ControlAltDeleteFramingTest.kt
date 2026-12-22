package com.heartpressed.simplehelptech.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ControlAltDeleteFramingTest {
    @Test
    fun firstStepWrapsRequestElevationAndRun() {
        val frame = ElevationAndRun.step1Frame("0")
        assertEquals(2, frame["plane"])
        @Suppress("UNCHECKED_CAST")
        val payload = frame["payload"] as Map<String, Any?>
        assertEquals(4, payload["plane"])
        @Suppress("UNCHECKED_CAST")
        val inner = payload["payload"] as Map<String, Any?>
        assertEquals(SHMsg.asyncCommand, inner["type"])
        assertEquals("0", inner["conv"])
        @Suppress("UNCHECKED_CAST")
        val command = inner["command"] as Map<String, Any?>
        assertEquals(65558, command["type"])
        @Suppress("UNCHECKED_CAST")
        val nested = command["command"] as Map<String, Any?>
        assertEquals(-1061158876, nested["type"])
        assertEquals(SHMsg.requestElevationAndRun, 65558)
        assertEquals(SHMsg.commandDoControlAltDelete, -1061158876)
    }

    @Test
    fun elevationReplyTriggersSecondAsyncCommandWithControlAltDelete() {
        val reply = JsonValue.parse("""{"type":65558,"command":{"type":-1061158876}}""")
        val followUp = ElevationAndRun.followUpCommand(from = reply)
        assertNotNull(followUp)
        assertEquals(-1061158876, followUp!!["type"])

        val frame = ElevationAndRun.step2Frame("1")
        @Suppress("UNCHECKED_CAST")
        val payload = frame["payload"] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val inner = payload["payload"] as Map<String, Any?>
        assertEquals(SHMsg.asyncCommand, inner["type"])
        assertEquals("1", inner["conv"])
        @Suppress("UNCHECKED_CAST")
        val command = inner["command"] as Map<String, Any?>
        assertEquals(-1061158876, command["type"])
    }

    @Test
    fun elevationErrorsDoNotSendFollowUp() {
        val elevation = JsonValue.parse("""{"type":-421134336}""")
        assertNull(ElevationAndRun.followUpCommand(from = elevation))
        val error = JsonValue.parse("""{"type":-286392320}""")
        assertNull(ElevationAndRun.followUpCommand(from = error))
    }
}
