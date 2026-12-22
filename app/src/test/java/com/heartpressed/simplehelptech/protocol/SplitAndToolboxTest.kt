package com.heartpressed.simplehelptech.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitAndToolboxTest {
    @Test
    fun splitDividerClampsDesktopFraction() {
        assertEquals(0.58f, SplitLayout.DEFAULT_FRACTION)
        assertEquals(SplitLayout.MIN_FRACTION, SplitLayout.clamp(0.01f))
        assertEquals(SplitLayout.MAX_FRACTION, SplitLayout.clamp(0.99f))
        val next = SplitLayout.desktopFraction(0.58f, 100f, 1000f)
        assertEquals(0.68f, next, 0.0001f)
    }

    @Test
    fun toolboxRunUsesProtocolCommandConstants() {
        val command = SessionMessages.runToolboxItem("tool-1", "Fix Printer")
        assertEquals(SHMsg.commandRunToolboxItem, command["type"])
        assertEquals(-1061158811, command["type"])
        assertEquals("tool-1", command["toolID"])
        assertEquals("Fix Printer", command["name"])
        val status = SessionMessages.toolboxItemStatus()
        assertEquals(-1061158810, status["type"])
        val frame = PlaneMultiplexer.wrapSession(4, SessionMessages.asyncCommand("3", command))
        assertEquals(2, frame["plane"])
        @Suppress("UNCHECKED_CAST")
        val payload = frame["payload"] as Map<String, Any?>
        assertEquals(4, payload["plane"])
        @Suppress("UNCHECKED_CAST")
        val inner = payload["payload"] as Map<String, Any?>
        assertEquals(SHMsg.asyncCommand, inner["type"])
        assertTrue(SessionMessages.terminalWinSize(24, 80)["type"] == SHMsg.terminalWinSize)
    }
}
