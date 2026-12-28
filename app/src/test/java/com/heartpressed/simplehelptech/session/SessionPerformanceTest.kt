package com.heartpressed.simplehelptech.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPerformanceTest {
    @Test
    fun latencyBandsMatchApprovedThresholds() {
        assertEquals(SessionStatBand.NEUTRAL, SessionStatThresholds.latencyBand(null))
        assertEquals(SessionStatBand.NEUTRAL, SessionStatThresholds.latencyBand(0))
        assertEquals(SessionStatBand.GOOD, SessionStatThresholds.latencyBand(1))
        assertEquals(SessionStatBand.GOOD, SessionStatThresholds.latencyBand(99))
        assertEquals(SessionStatBand.FAIR, SessionStatThresholds.latencyBand(100))
        assertEquals(SessionStatBand.FAIR, SessionStatThresholds.latencyBand(250))
        assertEquals(SessionStatBand.POOR, SessionStatThresholds.latencyBand(251))
        assertEquals(SessionStatBand.POOR, SessionStatThresholds.latencyBand(351))
    }

    @Test
    fun frameRateBandsKeepTwoFpsRedDuringActiveUse() {
        assertEquals(SessionStatBand.NEUTRAL, SessionStatThresholds.frameRateBand(null, activeUse = true))
        assertEquals(SessionStatBand.GOOD, SessionStatThresholds.frameRateBand(8.0, activeUse = true))
        assertEquals(SessionStatBand.GOOD, SessionStatThresholds.frameRateBand(12.0, activeUse = false))
        assertEquals(SessionStatBand.FAIR, SessionStatThresholds.frameRateBand(7.0, activeUse = true))
        assertEquals(SessionStatBand.FAIR, SessionStatThresholds.frameRateBand(3.0, activeUse = false))
        assertEquals(SessionStatBand.POOR, SessionStatThresholds.frameRateBand(2.0, activeUse = true))
        assertEquals(SessionStatBand.POOR, SessionStatThresholds.frameRateBand(1.0, activeUse = true))
        assertEquals(SessionStatBand.NEUTRAL, SessionStatThresholds.frameRateBand(2.0, activeUse = false))
    }

    @Test
    fun missingMeasurementsStayNeutralAndUsePlaceholderText() {
        val empty = SessionPerformance()
        assertEquals("— ms · — fps", empty.pillTitle)
        assertEquals(SessionStatBand.NEUTRAL, empty.latencyBand)
        assertEquals(SessionStatBand.NEUTRAL, empty.frameRateBand)
    }

    @Test
    fun trackerMeasuresLatencyFromInputToTheNextFrame() {
        val tracker = SessionPerformanceTracker()
        tracker.noteInput(1_000)
        val afterFrame = tracker.noteFrame(1_351)
        assertEquals(351, afterFrame.latencyMs)
        assertEquals(SessionStatBand.POOR, afterFrame.latencyBand)
        assertEquals("351 ms · 1 fps", afterFrame.pillTitle)
        assertTrue(afterFrame.activeUse)
        assertEquals(SessionStatBand.POOR, afterFrame.frameRateBand)
    }

    @Test
    fun trackerCountsFramesInsideAOneSecondWindow() {
        val tracker = SessionPerformanceTracker()
        var latest = SessionPerformance()
        repeat(8) { index ->
            latest = tracker.noteFrame(2_000L + index * 100L)
        }
        assertEquals(8.0, latest.framesPerSecond)
        assertEquals(SessionStatBand.GOOD, latest.frameRateBand)
        latest = tracker.noteFrame(3_701L)
        assertEquals(1.0, latest.framesPerSecond)
        latest = tracker.noteFrame(3_750L)
        latest = tracker.noteFrame(3_800L)
        assertEquals(3.0, latest.framesPerSecond)
        assertEquals(SessionStatBand.FAIR, latest.frameRateBand)
    }

    @Test
    fun idleLowFrameRateDoesNotStayRedAfterTheActiveWindow() {
        val tracker = SessionPerformanceTracker()
        tracker.noteInput(5_000)
        tracker.noteFrame(5_100)
        val later = tracker.noteFrame(8_000)
        assertEquals(1.0, later.framesPerSecond)
        assertEquals(false, later.activeUse)
        assertEquals(SessionStatBand.NEUTRAL, later.frameRateBand)
        assertEquals(100, later.latencyMs)
        assertEquals(SessionStatBand.FAIR, later.latencyBand)
    }

    @Test
    fun resetClearsMeasurementsWithoutInventingValues() {
        val tracker = SessionPerformanceTracker()
        tracker.noteInput(10)
        tracker.noteFrame(40)
        tracker.reset()
        val cleared = tracker.snapshot(50)
        assertNull(cleared.latencyMs)
        assertNull(cleared.framesPerSecond)
        assertEquals(SessionStatBand.NEUTRAL, cleared.latencyBand)
        assertEquals(SessionStatBand.NEUTRAL, cleared.frameRateBand)
    }
}
