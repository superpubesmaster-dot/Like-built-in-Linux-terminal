package com.example

import com.example.terminal.AnsiTerminalBuffer
import com.example.terminal.ShellCompleter
import com.example.terminal.TermColor
import com.example.terminal.TerminalControlListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class TerminalEngineTest {

    @Test
    fun ansiParser_handlesSgrColorsAndReset() {
        val buf = AnsiTerminalBuffer()
        buf.feed("\u001b[1;32muser\u001b[0m plain\n")
        val (lines, _) = buf.snapshot()
        assertEquals(1, lines.size)
        assertEquals("user plain", lines[0].plainText)
        assertTrue(lines[0].runs[0].style.bold)
        assertEquals(TermColor.Indexed(2), lines[0].runs[0].style.fg)
        assertEquals(TermColor.Default, lines[0].runs[1].style.fg)
    }

    @Test
    fun ansiParser_handles256AndTrueColorAndSplitChunks() {
        val buf = AnsiTerminalBuffer()
        buf.feed("\u001b[38;5;1")
        buf.feed("96mred\u001b[0m ")
        buf.feed("\u001b[38;2;10;20;30mrgb\u001b[0m\n")
        val (lines, _) = buf.snapshot()
        assertEquals("red rgb", lines[0].plainText)
        assertEquals(TermColor.Indexed(196), lines[0].runs[0].style.fg)
        assertEquals(TermColor.Rgb(10, 20, 30), lines[0].runs[2].style.fg)
    }

    @Test
    fun ansiParser_handlesCarriageReturnOverwrite() {
        val buf = AnsiTerminalBuffer()
        buf.feed("loading 10%\rloading 100%\n")
        val (lines, _) = buf.snapshot()
        assertEquals("loading 100%", lines[0].plainText)
    }

    @Test
    fun ansiParser_dispatchesOsc133CompletionMarker() {
        var lastExit = -1
        var lastPwd = ""
        var title = ""
        val buf = AnsiTerminalBuffer(
            listener = object : TerminalControlListener {
                override fun onTitleChanged(t: String) { title = t }
                override fun onCommandFinished(exitCode: Int, pwd: String) {
                    lastExit = exitCode
                    lastPwd = pwd
                }
            }
        )
        buf.feed("\u001b]0;~/projects\u0007hello\u001b]133;D;42;/home/user/projects\u0007")
        val (_, tail) = buf.snapshot()
        assertEquals("~/projects", title)
        assertEquals(42, lastExit)
        assertEquals("/home/user/projects", lastPwd)
        assertEquals("hello", tail.joinToString("") { it.text })
    }

    @Test
    fun ansiParser_handlesClearScreenAndAltBuffer() {
        val buf = AnsiTerminalBuffer()
        buf.feed("primary line\n")
        buf.feed("\u001b[?1049h")
        buf.feed("alt line\n")
        val (altLines, _) = buf.snapshot()
        assertEquals("alt line", altLines.first().plainText)
        buf.feed("\u001b[?1049l")
        val (restoredLines, _) = buf.snapshot()
        assertEquals("primary line", restoredLines.first().plainText)
        buf.feed("\u001b[2J\u001b[H")
        val (clearedLines, tail) = buf.snapshot()
        assertTrue(clearedLines.isEmpty())
        assertTrue(tail.isEmpty())
    }

    @Test
    fun shellCompleter_completesCommandsAndPaths() {
        val tempDir = Files.createTempDirectory("termshell_test").toFile()
        try {
            val fileA = tempDir.resolve("report_alpha.txt")
            val fileB = tempDir.resolve("report_beta.txt")
            val subDir = tempDir.resolve("scripts")
            fileA.writeText("a")
            fileB.writeText("b")
            subDir.mkdirs()

            val cmdRes = ShellCompleter.complete(
                input = "neof",
                cursorPos = 4,
                cwd = tempDir.absolutePath,
                homeDir = tempDir.absolutePath,
                pathEnv = "",
            )
            assertEquals("neofetch ", cmdRes.updatedInput)

            val pathRes = ShellCompleter.complete(
                input = "cat rep",
                cursorPos = 7,
                cwd = tempDir.absolutePath,
                homeDir = tempDir.absolutePath,
                pathEnv = "",
            )
            assertEquals("cat report_", pathRes.updatedInput)
            assertEquals(listOf("report_alpha.txt", "report_beta.txt"), pathRes.candidates)

            val dirRes = ShellCompleter.complete(
                input = "cd scr",
                cursorPos = 6,
                cwd = tempDir.absolutePath,
                homeDir = tempDir.absolutePath,
                pathEnv = "",
            )
            assertEquals("cd scripts/", dirRes.updatedInput)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
