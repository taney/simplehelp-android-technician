package com.heartpressed.simplehelptech.terminal

data class TerminalCell(
    val character: Char = ' ',
    val foreground: Int = ANSITerminal.DEFAULT_FG,
    val background: Int = ANSITerminal.DEFAULT_BG,
)

class ANSITerminal(
    rows: Int = 24,
    cols: Int = 80,
) {
    var rows: Int = rows.coerceAtLeast(MIN_ROWS)
        private set
    var cols: Int = cols.coerceAtLeast(MIN_COLS)
        private set
    var fontSize: Float = 13f

    var cursorRow: Int = 0
        private set
    var cursorCol: Int = 0
        private set

    private var currentFG: Int = DEFAULT_FG
    private var currentBG: Int = DEFAULT_BG
    private var pending: String = ""
    var revision: Int = 0
        private set
    var grid: Array<Array<TerminalCell>> = emptyGrid(this.rows, this.cols)
        private set

    fun resize(rows: Int, cols: Int) {
        val newRows = rows.coerceAtLeast(MIN_ROWS)
        val newCols = cols.coerceAtLeast(MIN_COLS)
        val next = emptyGrid(newRows, newCols)
        for (r in 0 until minOf(this.rows, newRows)) {
            for (c in 0 until minOf(this.cols, newCols)) {
                next[r][c] = grid[r][c]
            }
        }
        this.rows = newRows
        this.cols = newCols
        this.grid = next
        cursorRow = cursorRow.coerceAtMost(newRows - 1)
        cursorCol = cursorCol.coerceAtMost(newCols - 1)
        revision++
    }

    fun feed(text: String) {
        pending += text
        parse()
        revision++
    }

    fun reset() {
        pending = ""
        cursorRow = 0
        cursorCol = 0
        currentFG = DEFAULT_FG
        currentBG = DEFAULT_BG
        clear()
        revision++
    }

    fun lineText(row: Int): String {
        if (row !in grid.indices) return ""
        return grid[row].joinToString(separator = "") { it.character.toString() }
    }

    fun snapshotLines(): List<String> = (0 until rows).map { lineText(it) }

    private fun parse() {
        val scalars = pending.codePoints().toArray()
        var index = 0
        while (index < scalars.size) {
            if (scalars[index] == 0x1B) {
                if (index + 1 >= scalars.size) break
                val consumed = consumeEscape(scalars, index)
                if (consumed != null) {
                    index = consumed
                    continue
                } else {
                    break
                }
            }
            apply(scalars[index])
            index++
        }
        pending = if (index >= scalars.size) {
            ""
        } else {
            String(scalars, index, scalars.size - index)
        }
    }

    private fun consumeEscape(scalars: IntArray, start: Int): Int? {
        val next = start + 1
        if (next >= scalars.size) return null
        val marker = scalars[next]
        if (marker == '['.code) {
            return consumeCSI(scalars, next + 1)
        }
        if (marker == ']'.code) {
            return consumeOSC(scalars, next + 1)
        }
        return next + 1
    }

    private fun consumeCSI(scalars: IntArray, start: Int): Int? {
        var cursor = start
        val params = StringBuilder()
        while (cursor < scalars.size) {
            val ch = scalars[cursor].toChar()
            if (ch.isLetter() || ch == '@') {
                applyCSI(params.toString(), ch)
                return cursor + 1
            }
            params.append(ch)
            cursor++
        }
        return null
    }

    private fun consumeOSC(scalars: IntArray, start: Int): Int? {
        var cursor = start
        while (cursor < scalars.size) {
            if (scalars[cursor] == 0x07) {
                return cursor + 1
            }
            if (scalars[cursor] == 0x1B) {
                val next = cursor + 1
                if (next >= scalars.size) return null
                if (scalars[next] == '\\'.code) {
                    return next + 1
                }
            }
            cursor++
        }
        return null
    }

    private fun applyCSI(params: String, command: Char) {
        if (params.startsWith("?")) {
            return
        }
        val values = params.split(';').mapNotNull { it.toIntOrNull() }
        when (command) {
            'A' -> cursorRow = (cursorRow - (values.firstOrNull() ?: 1)).coerceAtLeast(0)
            'B' -> cursorRow = (cursorRow + (values.firstOrNull() ?: 1)).coerceAtMost(rows - 1)
            'C' -> cursorCol = (cursorCol + (values.firstOrNull() ?: 1)).coerceAtMost(cols - 1)
            'D' -> cursorCol = (cursorCol - (values.firstOrNull() ?: 1)).coerceAtLeast(0)
            'G' -> cursorCol = ((values.firstOrNull() ?: 1) - 1).coerceIn(0, cols - 1)
            'H', 'f' -> {
                cursorRow = ((values.firstOrNull() ?: 1) - 1).coerceIn(0, rows - 1)
                cursorCol = ((values.getOrNull(1) ?: 1) - 1).coerceIn(0, cols - 1)
            }
            'J' -> eraseDisplay(values.firstOrNull() ?: 0)
            'K' -> eraseLine(values.firstOrNull() ?: 0)
            'm' -> applySGR(if (values.isEmpty()) listOf(0) else values)
        }
    }

    private fun eraseLine(mode: Int) {
        when (mode) {
            1 -> for (c in 0..cursorCol) grid[cursorRow][c] = blank()
            2 -> for (c in 0 until cols) grid[cursorRow][c] = blank()
            else -> for (c in cursorCol until cols) grid[cursorRow][c] = blank()
        }
    }

    private fun eraseDisplay(mode: Int) {
        when (mode) {
            1 -> {
                for (r in 0 until cursorRow) {
                    for (c in 0 until cols) grid[r][c] = blank()
                }
                eraseLine(1)
            }
            2, 3 -> clear()
            else -> {
                eraseLine(0)
                if (cursorRow + 1 < rows) {
                    for (r in (cursorRow + 1) until rows) {
                        for (c in 0 until cols) grid[r][c] = blank()
                    }
                }
            }
        }
    }

    private fun applySGR(values: List<Int>) {
        for (value in values) {
            when (value) {
                0 -> {
                    currentFG = DEFAULT_FG
                    currentBG = DEFAULT_BG
                }
                30, 90 -> currentFG = 0xFF9E9E9E.toInt()
                31, 91 -> currentFG = 0xFFFF5252.toInt()
                32, 92 -> currentFG = DEFAULT_FG
                33, 93 -> currentFG = 0xFFFFEB3B.toInt()
                34, 94 -> currentFG = 0xFF448AFF.toInt()
                35, 95 -> currentFG = 0xFFE040FB.toInt()
                36, 96 -> currentFG = 0xFF18FFFF.toInt()
                37, 97 -> currentFG = 0xFFFFFFFF.toInt()
                40 -> currentBG = DEFAULT_BG
                41 -> currentBG = 0x66FF5252
                42 -> currentBG = 0x4D00E676
                44 -> currentBG = 0x4D448AFF
            }
        }
    }

    private fun apply(codePoint: Int) {
        when (codePoint) {
            0x0D -> cursorCol = 0
            0x0A -> {
                cursorRow += 1
                if (cursorRow >= rows) scroll()
            }
            0x08 -> cursorCol = (cursorCol - 1).coerceAtLeast(0)
            0x09 -> cursorCol = (((cursorCol / 8) + 1) * 8).coerceAtMost(cols - 1)
            else -> {
                if (cursorCol >= cols) {
                    cursorCol = 0
                    cursorRow += 1
                    if (cursorRow >= rows) scroll()
                }
                val ch = if (codePoint in 0..0xFFFF) codePoint.toChar() else '?'
                grid[cursorRow][cursorCol] = TerminalCell(
                    character = ch,
                    foreground = currentFG,
                    background = currentBG,
                )
                cursorCol += 1
            }
        }
    }

    private fun scroll() {
        for (r in 1 until rows) {
            grid[r - 1] = grid[r]
        }
        grid[rows - 1] = Array(cols) { blank() }
        cursorRow = rows - 1
    }

    private fun clear() {
        grid = emptyGrid(rows, cols)
        cursorRow = 0
        cursorCol = 0
    }

    private fun blank(): TerminalCell = TerminalCell(
        character = ' ',
        foreground = currentFG,
        background = currentBG,
    )

    private fun emptyGrid(rows: Int, cols: Int): Array<Array<TerminalCell>> {
        return Array(rows) { Array(cols) { TerminalCell(foreground = currentFG, background = currentBG) } }
    }

    companion object {
        const val MIN_ROWS = 10
        const val MIN_COLS = 30
        const val DEFAULT_FG: Int = 0xFF00E676.toInt()
        const val DEFAULT_BG: Int = 0xFF000000.toInt()

        fun gridFor(widthPx: Float, heightPx: Float, glyphWidth: Float, glyphHeight: Float): Pair<Int, Int> {
            val cols = maxOf(MIN_COLS, (widthPx / glyphWidth.coerceAtLeast(1f)).toInt())
            val rows = maxOf(MIN_ROWS, (heightPx / glyphHeight.coerceAtLeast(1f)).toInt())
            return rows to cols
        }
    }
}
