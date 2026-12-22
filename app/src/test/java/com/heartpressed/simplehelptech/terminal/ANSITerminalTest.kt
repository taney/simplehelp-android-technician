package com.heartpressed.simplehelptech.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ANSITerminalTest {
    @Test
    fun crlfIsHandledAsSeparateCarriageReturnAndLineFeed() {
        val terminal = ANSITerminal(rows = 10, cols = 30)
        terminal.feed("Hello\r\nWorld")
        assertEquals("Hello", terminal.lineText(0).trimEnd())
        assertEquals("World", terminal.lineText(1).trimEnd())
        assertFalse(terminal.lineText(0).contains('\r'))
        assertFalse(terminal.lineText(0).contains('\n'))
        assertEquals(1, terminal.cursorRow)
        assertEquals(5, terminal.cursorCol)
    }

    @Test
    fun cursorMovementCsiUpdatesRowAndColumn() {
        val terminal = ANSITerminal(rows = 10, cols = 30)
        terminal.feed("ABCDE")
        terminal.feed("\u001B[2D")
        assertEquals(3, terminal.cursorCol)
        terminal.feed("\u001B[B")
        assertEquals(1, terminal.cursorRow)
        terminal.feed("\u001B[3;5H")
        assertEquals(2, terminal.cursorRow)
        assertEquals(4, terminal.cursorCol)
        terminal.feed("Z")
        assertEquals('Z', terminal.grid[2][4].character)
    }

    @Test
    fun printableWordsAreNotWrappedMidWordWhenTheyFitTheLine() {
        val terminal = ANSITerminal(rows = 10, cols = 30)
        terminal.feed("supercalifragilistic")
        assertEquals("supercalifragilistic", terminal.lineText(0).trimEnd())
        assertEquals("", terminal.lineText(1).trim())
        assertEquals(0, terminal.cursorRow)
        assertEquals(20, terminal.cursorCol)
    }

    @Test
    fun crlfDoesNotInsertControlCharactersOrSplitWords() {
        val terminal = ANSITerminal(rows = 10, cols = 40)
        terminal.feed("alpha beta\r\ngamma delta")
        assertEquals("alpha beta", terminal.lineText(0).trimEnd())
        assertEquals("gamma delta", terminal.lineText(1).trimEnd())
        assertTrue(terminal.snapshotLines().none { line -> line.any { it.code < 32 } })
    }

    @Test
    fun incompleteEscapeSequenceIsBufferedAcrossFeeds() {
        val terminal = ANSITerminal(rows = 10, cols = 30)
        terminal.feed("Hi\u001B")
        terminal.feed("[2C!")
        assertEquals('H', terminal.grid[0][0].character)
        assertEquals('i', terminal.grid[0][1].character)
        assertEquals('!', terminal.grid[0][4].character)
    }
}
