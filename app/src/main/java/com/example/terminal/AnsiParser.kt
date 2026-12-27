package com.example.terminal

import kotlin.math.max
import kotlin.math.min

/**
 * Callback interface for out-of-band terminal control events emitted by ANSI/OSC streams.
 */
interface TerminalControlListener {
    fun onTitleChanged(title: String) {}
    fun onCommandFinished(exitCode: Int, pwd: String) {}
    fun onBell() {}
}

/**
 * Stateful ANSI / VT100 / xterm-256color / 24-bit TrueColor terminal emulator screen buffer.
 * Supports streaming chunks split mid-sequence, SGR styling, carriage return overwrites,
 * cursor motion, line/screen erase, alternate screen buffer, and bounded scrollback.
 */
class AnsiTerminalBuffer(
    private var maxScrollback: Int = 3000,
    private val listener: TerminalControlListener? = null,
) {
    private enum class ParseState {
        NORMAL,
        ESC,
        CSI,
        OSC,
        OSC_ESC,
    }

    private data class StyledChar(
        val ch: Char,
        val style: TermTextStyle,
    )

    private var parseState = ParseState.NORMAL
    private val csiBuffer = StringBuilder()
    private val oscBuffer = StringBuilder()
    private var currentStyle = TermTextStyle.Default

    private val primaryScrollback = ArrayDeque<TerminalLine>()
    private val primaryLines = ArrayList<MutableList<StyledChar>>()
    private val altLines = ArrayList<MutableList<StyledChar>>()
    private var inAltScreen = false

    private var cursorRow = 0
    private var cursorCol = 0
    private var savedRow = 0
    private var savedCol = 0

    private var nextLineId = 1L
    private var lastWasCr = false

    var windowTitle: String = ""
        private set

    init {
        primaryLines.add(ArrayList())
        altLines.add(ArrayList())
    }

    fun updateScrollbackLimit(limit: Int) {
        maxScrollback = limit.coerceIn(200, 20000)
        while (primaryScrollback.size > maxScrollback) {
            primaryScrollback.removeFirst()
        }
    }

    @Synchronized
    fun feed(text: String) {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when (parseState) {
                ParseState.NORMAL -> handleNormal(ch)
                ParseState.ESC -> handleEsc(ch)
                ParseState.CSI -> handleCsi(ch)
                ParseState.OSC -> handleOsc(ch)
                ParseState.OSC_ESC -> {
                    if (ch == '\\') {
                        dispatchOsc(oscBuffer.toString())
                        oscBuffer.clear()
                        parseState = ParseState.NORMAL
                    } else {
                        oscBuffer.append('\u001b').append(ch)
                        parseState = ParseState.OSC
                    }
                }
            }
            i++
        }
    }

    private fun activeLines(): ArrayList<MutableList<StyledChar>> =
        if (inAltScreen) altLines else primaryLines

    private fun ensureRowExists(row: Int) {
        val lines = activeLines()
        while (lines.size <= row) {
            lines.add(ArrayList())
        }
    }

    private fun handleNormal(ch: Char) {
        if (lastWasCr && ch == '\n') {
            lastWasCr = false
            lineFeed()
            return
        }
        lastWasCr = false

        when (ch) {
            '\u001b' -> parseState = ParseState.ESC
            '\r' -> {
                cursorCol = 0
                lastWasCr = true
            }
            '\n' -> lineFeed()
            '\b' -> {
                if (cursorCol > 0) cursorCol--
            }
            '\t' -> {
                val nextStop = ((cursorCol / 8) + 1) * 8
                while (cursorCol < nextStop) {
                    putChar(' ')
                }
            }
            '\u0007' -> listener?.onBell()
            '\u0000', '\u000f', '\u000e' -> Unit // ignore NUL / shift in-out
            else -> {
                if (ch.code >= 32) {
                    putChar(ch)
                }
            }
        }
    }

    private fun putChar(ch: Char) {
        ensureRowExists(cursorRow)
        val line = activeLines()[cursorRow]
        while (line.size < cursorCol) {
            line.add(StyledChar(' ', TermTextStyle.Default))
        }
        val cell = StyledChar(ch, currentStyle)
        if (cursorCol < line.size) {
            line[cursorCol] = cell
        } else {
            line.add(cell)
        }
        cursorCol++
    }

    private fun lineFeed() {
        val lines = activeLines()
        cursorCol = 0
        if (!inAltScreen && cursorRow == lines.lastIndex) {
            // Flush top line to scrollback when active screen grows past working viewport
            if (lines.size >= 40) {
                val flushed = lines.removeAt(0)
                pushScrollback(flushed)
                lines.add(ArrayList())
                cursorRow = lines.lastIndex
            } else {
                lines.add(ArrayList())
                cursorRow++
            }
        } else {
            cursorRow++
            ensureRowExists(cursorRow)
        }
    }

    private fun pushScrollback(raw: List<StyledChar>) {
        primaryScrollback.addLast(toTerminalLine(raw))
        while (primaryScrollback.size > maxScrollback) {
            primaryScrollback.removeFirst()
        }
    }

    private fun handleEsc(ch: Char) {
        when (ch) {
            '[' -> {
                csiBuffer.clear()
                parseState = ParseState.CSI
            }
            ']' -> {
                oscBuffer.clear()
                parseState = ParseState.OSC
            }
            '7' -> {
                savedRow = cursorRow
                savedCol = cursorCol
                parseState = ParseState.NORMAL
            }
            '8' -> {
                cursorRow = savedRow.coerceAtLeast(0)
                cursorCol = savedCol.coerceAtLeast(0)
                parseState = ParseState.NORMAL
            }
            'c' -> {
                reset()
                parseState = ParseState.NORMAL
            }
            '(', ')', '*', '+' -> {
                // Character set designation; keep simple by ignoring gracefully
                parseState = ParseState.NORMAL
            }
            else -> parseState = ParseState.NORMAL
        }
    }

    private fun handleCsi(ch: Char) {
        // Final byte of CSI sequence is in 0x40..0x7E
        if (ch.code in 0x40..0x7E) {
            dispatchCsi(csiBuffer.toString(), ch)
            csiBuffer.clear()
            parseState = ParseState.NORMAL
        } else {
            if (csiBuffer.length < 128) {
                csiBuffer.append(ch)
            } else {
                csiBuffer.clear()
                parseState = ParseState.NORMAL
            }
        }
    }

    private fun handleOsc(ch: Char) {
        when (ch) {
            '\u0007' -> {
                dispatchOsc(oscBuffer.toString())
                oscBuffer.clear()
                parseState = ParseState.NORMAL
            }
            '\u001b' -> parseState = ParseState.OSC_ESC
            else -> {
                if (oscBuffer.length < 2048) {
                    oscBuffer.append(ch)
                } else {
                    oscBuffer.clear()
                    parseState = ParseState.NORMAL
                }
            }
        }
    }

    private fun dispatchOsc(payload: String) {
        val semi = payload.indexOf(';')
        if (semi < 0) return
        val code = payload.substring(0, semi)
        val data = payload.substring(semi + 1)
        when (code) {
            "0", "2" -> {
                windowTitle = data
                listener?.onTitleChanged(data)
            }
            "133" -> {
                // Custom OSC 133;D;<exitCode>;<pwd> marker emitted after command finishes
                if (data.startsWith("D;")) {
                    val rest = data.removePrefix("D;")
                    val sep = rest.indexOf(';')
                    val exitCode = if (sep >= 0) {
                        rest.substring(0, sep).toIntOrNull() ?: 0
                    } else {
                        rest.toIntOrNull() ?: 0
                    }
                    val pwd = if (sep >= 0) rest.substring(sep + 1) else ""
                    listener?.onCommandFinished(exitCode, pwd)
                }
            }
        }
    }

    private fun dispatchCsi(rawParams: String, finalChar: Char) {
        val isPrivate = rawParams.startsWith("?")
        val clean = if (isPrivate) rawParams.substring(1) else rawParams
        val params = if (clean.isEmpty()) {
            emptyList()
        } else {
            clean.split(';').map { it.toIntOrNull() ?: 0 }
        }

        if (isPrivate) {
            if (finalChar == 'h' || finalChar == 'l') {
                val enable = finalChar == 'h'
                for (p in params) {
                    if (p == 1049 || p == 1047 || p == 47) {
                        if (enable && !inAltScreen) {
                            savedRow = cursorRow
                            savedCol = cursorCol
                            inAltScreen = true
                            altLines.clear()
                            altLines.add(ArrayList())
                            cursorRow = 0
                            cursorCol = 0
                        } else if (!enable && inAltScreen) {
                            inAltScreen = false
                            cursorRow = savedRow.coerceIn(0, max(0, primaryLines.lastIndex))
                            cursorCol = savedCol.coerceAtLeast(0)
                        }
                    }
                }
            }
            return
        }

        val first = params.firstOrNull()?.takeIf { it > 0 } ?: 1
        when (finalChar) {
            'm' -> applySgr(if (params.isEmpty()) listOf(0) else params)
            'A' -> cursorRow = max(0, cursorRow - first)
            'B' -> {
                cursorRow += first
                ensureRowExists(cursorRow)
            }
            'C' -> cursorCol += first
            'D' -> cursorCol = max(0, cursorCol - first)
            'E' -> {
                cursorRow += first
                cursorCol = 0
                ensureRowExists(cursorRow)
            }
            'F' -> {
                cursorRow = max(0, cursorRow - first)
                cursorCol = 0
            }
            'G' -> cursorCol = max(0, first - 1)
            'H', 'f' -> {
                val r = (params.getOrNull(0)?.takeIf { it > 0 } ?: 1) - 1
                val c = (params.getOrNull(1)?.takeIf { it > 0 } ?: 1) - 1
                cursorRow = r
                cursorCol = c
                ensureRowExists(cursorRow)
            }
            's' -> {
                savedRow = cursorRow
                savedCol = cursorCol
            }
            'u' -> {
                cursorRow = savedRow.coerceAtLeast(0)
                cursorCol = savedCol.coerceAtLeast(0)
            }
            'J' -> eraseDisplay(params.firstOrNull() ?: 0)
            'K' -> eraseLine(params.firstOrNull() ?: 0)
        }
    }

    private fun eraseDisplay(mode: Int) {
        val lines = activeLines()
        when (mode) {
            0 -> {
                // Cursor to end of display
                if (cursorRow in lines.indices) {
                    val line = lines[cursorRow]
                    if (cursorCol < line.size) {
                        line.subList(cursorCol, line.size).clear()
                    }
                    if (cursorRow + 1 < lines.size) {
                        lines.subList(cursorRow + 1, lines.size).clear()
                    }
                }
            }
            1 -> {
                // Start of display to cursor
                for (r in 0 until min(cursorRow, lines.size)) {
                    lines[r].clear()
                }
                if (cursorRow in lines.indices) {
                    val line = lines[cursorRow]
                    val end = min(cursorCol + 1, line.size)
                    for (c in 0 until end) {
                        line[c] = StyledChar(' ', TermTextStyle.Default)
                    }
                }
            }
            2, 3 -> {
                // Clear screen (mode 3 also clears scrollback)
                if (mode == 3 && !inAltScreen) {
                    primaryScrollback.clear()
                }
                lines.clear()
                lines.add(ArrayList())
                cursorRow = 0
                cursorCol = 0
            }
        }
    }

    private fun eraseLine(mode: Int) {
        ensureRowExists(cursorRow)
        val line = activeLines()[cursorRow]
        when (mode) {
            0 -> {
                if (cursorCol < line.size) {
                    line.subList(cursorCol, line.size).clear()
                }
            }
            1 -> {
                val end = min(cursorCol + 1, line.size)
                for (c in 0 until end) {
                    line[c] = StyledChar(' ', TermTextStyle.Default)
                }
            }
            2 -> line.clear()
        }
    }

    private fun applySgr(params: List<Int>) {
        var i = 0
        while (i < params.size) {
            when (val code = params[i]) {
                0 -> currentStyle = TermTextStyle.Default
                1 -> currentStyle = currentStyle.copy(bold = true)
                2 -> currentStyle = currentStyle.copy(dim = true)
                3 -> currentStyle = currentStyle.copy(italic = true)
                4 -> currentStyle = currentStyle.copy(underline = true)
                5, 6 -> Unit // blink ignored for readability
                7 -> currentStyle = currentStyle.copy(reverse = true)
                8 -> currentStyle = currentStyle.copy(hidden = true)
                9 -> currentStyle = currentStyle.copy(strikethrough = true)
                22 -> currentStyle = currentStyle.copy(bold = false, dim = false)
                23 -> currentStyle = currentStyle.copy(italic = false)
                24 -> currentStyle = currentStyle.copy(underline = false)
                27 -> currentStyle = currentStyle.copy(reverse = false)
                28 -> currentStyle = currentStyle.copy(hidden = false)
                29 -> currentStyle = currentStyle.copy(strikethrough = false)
                in 30..37 -> currentStyle = currentStyle.copy(fg = TermColor.Indexed(code - 30))
                39 -> currentStyle = currentStyle.copy(fg = TermColor.Default)
                in 40..47 -> currentStyle = currentStyle.copy(bg = TermColor.Indexed(code - 40))
                49 -> currentStyle = currentStyle.copy(bg = TermColor.Default)
                in 90..97 -> currentStyle = currentStyle.copy(fg = TermColor.Indexed(code - 90 + 8))
                in 100..107 -> currentStyle = currentStyle.copy(bg = TermColor.Indexed(code - 100 + 8))
                38, 48 -> {
                    val isFg = code == 38
                    val mode = params.getOrNull(i + 1)
                    if (mode == 5) {
                        val idx = params.getOrNull(i + 2)?.coerceIn(0, 255) ?: 0
                        currentStyle = if (isFg) {
                            currentStyle.copy(fg = TermColor.Indexed(idx))
                        } else {
                            currentStyle.copy(bg = TermColor.Indexed(idx))
                        }
                        i += 2
                    } else if (mode == 2) {
                        val r = params.getOrNull(i + 2)?.coerceIn(0, 255) ?: 0
                        val g = params.getOrNull(i + 3)?.coerceIn(0, 255) ?: 0
                        val b = params.getOrNull(i + 4)?.coerceIn(0, 255) ?: 0
                        currentStyle = if (isFg) {
                            currentStyle.copy(fg = TermColor.Rgb(r, g, b))
                        } else {
                            currentStyle.copy(bg = TermColor.Rgb(r, g, b))
                        }
                        i += 4
                    }
                }
            }
            i++
        }
    }

    @Synchronized
    fun clearScreen() {
        val lines = activeLines()
        if (!inAltScreen) {
            primaryScrollback.clear()
        }
        lines.clear()
        lines.add(ArrayList())
        cursorRow = 0
        cursorCol = 0
    }

    @Synchronized
    fun reset() {
        currentStyle = TermTextStyle.Default
        parseState = ParseState.NORMAL
        csiBuffer.clear()
        oscBuffer.clear()
        inAltScreen = false
        primaryScrollback.clear()
        primaryLines.clear()
        primaryLines.add(ArrayList())
        altLines.clear()
        altLines.add(ArrayList())
        cursorRow = 0
        cursorCol = 0
        savedRow = 0
        savedCol = 0
    }

    @Synchronized
    fun appendStyledLine(runs: List<StyledRun>) {
        ensureRowExists(cursorRow)
        val line = activeLines()[cursorRow]
        for (run in runs) {
            for (ch in run.text) {
                line.add(StyledChar(ch, run.style))
            }
        }
        lineFeed()
    }

    /**
     * Returns completed lines plus the active line where the prompt/input sits.
     */
    @Synchronized
    fun snapshot(): Pair<List<TerminalLine>, List<StyledRun>> {
        val history = ArrayList<TerminalLine>()
        if (!inAltScreen) {
            history.addAll(primaryScrollback)
        }
        val active = activeLines()
        val lastIdx = active.lastIndex
        for (i in 0 until lastIdx) {
            history.add(toTerminalLine(active[i]))
        }
        val tail = if (lastIdx >= 0) toRuns(active[lastIdx]) else emptyList()
        return history to tail
    }

    @Synchronized
    fun exportPlainText(): String {
        val (history, tail) = snapshot()
        return buildString {
            for (line in history) {
                appendLine(line.plainText)
            }
            if (tail.isNotEmpty()) {
                for (run in tail) append(run.text)
            }
        }
    }

    private fun toTerminalLine(chars: List<StyledChar>): TerminalLine {
        return TerminalLine(id = nextLineId++, runs = toRuns(chars))
    }

    private fun toRuns(chars: List<StyledChar>): List<StyledRun> {
        if (chars.isEmpty()) return emptyList()
        val result = ArrayList<StyledRun>()
        var style = chars[0].style
        val sb = StringBuilder()
        for (sc in chars) {
            if (sc.style == style) {
                sb.append(sc.ch)
            } else {
                result.add(StyledRun(sb.toString(), style))
                sb.clear()
                style = sc.style
                sb.append(sc.ch)
            }
        }
        if (sb.isNotEmpty()) {
            result.add(StyledRun(sb.toString(), style))
        }
        return result
    }
}
