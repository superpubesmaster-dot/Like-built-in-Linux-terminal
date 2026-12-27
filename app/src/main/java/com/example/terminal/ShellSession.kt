package com.example.terminal

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.util.UUID

/**
 * Manages one live persistent Linux shell session backed by `/system/bin/sh`.
 *
 * - Real POSIX execution: variables, pipes, redirections, loops, scripts, and `cd` persist.
 * - Uses hidden OSC 133;D;<exit>;<pwd> markers to accurately sync exit status and `$PWD`.
 * - Sends subsequent lines directly to live stdin while a command is running.
 * - Supports authentic terminal behaviors: ANSI colorized `ls`, `neofetch`, `history`,
 *   `!!`/`!n` history expansion, `clear`, `reset`, `nano`/`vi`/`vim` editor trigger,
 *   and real Ctrl+C interruption.
 */
class ShellSession(
    private val context: Context,
    private val homeDir: File,
    private val tmpDir: File,
    val id: String = UUID.randomUUID().toString(),
    private val onBellEvent: () -> Unit = {},
    private val onRequestCloseTab: (String) -> Unit = {},
    private val paletteNameProvider: () -> String = { "Adwaita Dark" },
    initialScrollbackLimit: Int = 3000,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val userName: String = "user"
    val hostName: String = Build.MODEL
        .lowercase()
        .replace(Regex("[^a-z0-9-]"), "")
        .take(12)
        .ifBlank { "linux" }
    val shellPath: String = "/system/bin/sh"
    val pathEnv: String = listOf(
        "/system/bin",
        "/system/xbin",
        "/vendor/bin",
        "/sbin",
        "/bin",
        File(homeDir, "scripts").absolutePath,
    ).joinToString(":")

    private var process: Process? = null
    private var stdinWriter: BufferedWriter? = null
    private var stdoutJob: Job? = null
    private var stderrJob: Job? = null

    private var cwd: String = homeDir.absolutePath
    private var lastExitCode: Int = 0
    private var customTitle: String = ""
    private var isRunningCommand: Boolean = false
    private var activeCommandLabel: String = ""

    private val historyFile = File(homeDir, ".bash_history")
    private val commandHistory = ArrayList<String>()
    private var historyBrowseIndex: Int = -1
    private var savedDraftInput: String = ""

    private var inputBuffer: String = ""
    private var inputCursorPos: Int = 0
    private var editorState: NanoEditorState? = null
    private var reverseSearchState: ReverseSearchState? = null
    private var tabCompletionHints: List<String> = emptyList()

    private val buffer = AnsiTerminalBuffer(
        maxScrollback = initialScrollbackLimit,
        listener = object : TerminalControlListener {
            override fun onTitleChanged(title: String) {
                customTitle = title.trim()
                emitSnapshot()
            }

            override fun onCommandFinished(exitCode: Int, pwd: String) {
                lastExitCode = exitCode
                if (pwd.isNotBlank() && File(pwd).isDirectory) {
                    cwd = pwd
                }
                isRunningCommand = false
                activeCommandLabel = ""
                emitSnapshot()
            }

            override fun onBell() {
                onBellEvent()
            }
        },
    )

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<TabSnapshot> = _snapshot.asStateFlow()

    private var emitScheduled = false

    init {
        loadHistory()
        emitWelcomeBanner()
        startShellProcess(preserveCwd = false)
    }

    private fun emitWelcomeBanner() {
        val osLine = "TermShell Linux Environment — Android ${Build.VERSION.RELEASE} (${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm"})"
        buffer.feed("\u001b[1;32m$osLine\u001b[0m\n")
        buffer.feed("\u001b[90mShell: $shellPath  •  Home: ~\u001b[0m\n")
        buffer.feed("\u001b[90mType \u001b[0;36mhelp\u001b[90m for shortcuts, \u001b[0;36mneofetch\u001b[90m for sysinfo, or \u001b[0;36mnano README.md\u001b[90m to edit.\u001b[0m\n\n")
        emitSnapshot()
    }

    private fun startShellProcess(preserveCwd: Boolean) {
        stopProcessOnly()
        val startDir = if (preserveCwd && File(cwd).isDirectory) File(cwd) else homeDir
        try {
            val pb = ProcessBuilder(shellPath)
            pb.directory(startDir)
            pb.redirectErrorStream(false)
            val env = pb.environment()
            env["HOME"] = homeDir.absolutePath
            env["PWD"] = startDir.absolutePath
            env["TMPDIR"] = tmpDir.absolutePath
            env["TERM"] = "xterm-256color"
            env["COLORTERM"] = "truecolor"
            env["SHELL"] = shellPath
            env["USER"] = userName
            env["LOGNAME"] = userName
            env["HOSTNAME"] = hostName
            env["HISTFILE"] = historyFile.absolutePath
            env["PATH"] = pathEnv
            env["EDITOR"] = "nano"
            env["LC_ALL"] = "C.UTF-8"

            val proc = pb.start()
            process = proc
            stdinWriter = BufferedWriter(OutputStreamWriter(proc.outputStream))

            // Source ~/.shrc silently so aliases and functions are ready immediately
            stdinWriter?.apply {
                write("[ -f \"\$HOME/.shrc\" ] && . \"\$HOME/.shrc\" 2>/dev/null\n")
                flush()
            }

            stdoutJob = scope.launch {
                val reader = proc.inputStream
                val chunk = ByteArray(4096)
                try {
                    while (isActive) {
                        val read = reader.read(chunk)
                        if (read == -1) break
                        if (read > 0) {
                            buffer.feed(String(chunk, 0, read, Charsets.UTF_8))
                            scheduleEmit()
                        }
                    }
                } catch (_: Throwable) {
                    // Process closed or interrupted
                }
            }

            stderrJob = scope.launch {
                val reader = proc.errorStream
                val chunk = ByteArray(4096)
                try {
                    while (isActive) {
                        val read = reader.read(chunk)
                        if (read == -1) break
                        if (read > 0) {
                            buffer.feed(String(chunk, 0, read, Charsets.UTF_8))
                            scheduleEmit()
                        }
                    }
                } catch (_: Throwable) {
                    // Process closed or interrupted
                }
            }
        } catch (t: Throwable) {
            buffer.feed("\u001b[1;31mFailed to launch shell: ${t.message}\u001b[0m\n")
            emitSnapshot()
        }
    }

    private fun stopProcessOnly() {
        stdoutJob?.cancel()
        stderrJob?.cancel()
        try {
            stdinWriter?.close()
        } catch (_: Throwable) {
        }
        stdinWriter = null
        try {
            process?.destroy()
        } catch (_: Throwable) {
        }
        process = null
    }

    fun updateScrollbackLimit(limit: Int) {
        buffer.updateScrollbackLimit(limit)
        emitSnapshot()
    }

    fun updateInput(newText: String, newCursor: Int = newText.length) {
        inputBuffer = newText
        inputCursorPos = newCursor.coerceIn(0, newText.length)
        tabCompletionHints = emptyList()
        if (historyBrowseIndex != -1 && newText != commandHistory.getOrNull(historyBrowseIndex)) {
            historyBrowseIndex = -1
        }
        emitSnapshot()
    }

    fun insertAtCursor(snippet: String) {
        val before = inputBuffer.substring(0, inputCursorPos.coerceIn(0, inputBuffer.length))
        val after = inputBuffer.substring(inputCursorPos.coerceIn(0, inputBuffer.length))
        val updated = before + snippet + after
        updateInput(updated, before.length + snippet.length)
    }

    fun moveCursor(delta: Int) {
        inputCursorPos = (inputCursorPos + delta).coerceIn(0, inputBuffer.length)
        emitSnapshot()
    }

    fun moveCursorToStart() {
        inputCursorPos = 0
        emitSnapshot()
    }

    fun moveCursorToEnd() {
        inputCursorPos = inputBuffer.length
        emitSnapshot()
    }

    fun deleteWordBackward() {
        if (inputCursorPos == 0) return
        val before = inputBuffer.substring(0, inputCursorPos)
        val after = inputBuffer.substring(inputCursorPos)
        val trimmed = before.trimEnd()
        val cut = trimmed.lastIndexOf(' ').let { if (it < 0) 0 else it + 1 }
        updateInput(before.substring(0, cut) + after, cut)
    }

    fun killToEnd() {
        updateInput(inputBuffer.substring(0, inputCursorPos), inputCursorPos)
    }

    fun killToStart() {
        updateInput(inputBuffer.substring(inputCursorPos), 0)
    }

    fun historyPrevious() {
        if (commandHistory.isEmpty()) return
        if (historyBrowseIndex == -1) {
            savedDraftInput = inputBuffer
            historyBrowseIndex = commandHistory.lastIndex
        } else if (historyBrowseIndex > 0) {
            historyBrowseIndex--
        }
        val item = commandHistory[historyBrowseIndex]
        inputBuffer = item
        inputCursorPos = item.length
        tabCompletionHints = emptyList()
        emitSnapshot()
    }

    fun historyNext() {
        if (historyBrowseIndex == -1) return
        if (historyBrowseIndex < commandHistory.lastIndex) {
            historyBrowseIndex++
            val item = commandHistory[historyBrowseIndex]
            inputBuffer = item
            inputCursorPos = item.length
        } else {
            historyBrowseIndex = -1
            inputBuffer = savedDraftInput
            inputCursorPos = savedDraftInput.length
        }
        tabCompletionHints = emptyList()
        emitSnapshot()
    }

    fun triggerTabCompletion() {
        if (isRunningCommand) return
        val res = ShellCompleter.complete(
            input = inputBuffer,
            cursorPos = inputCursorPos,
            cwd = cwd,
            homeDir = homeDir.absolutePath,
            pathEnv = pathEnv,
        )
        inputBuffer = res.updatedInput
        inputCursorPos = res.updatedCursor
        tabCompletionHints = res.candidates.take(40)
        emitSnapshot()
    }

    // --- Reverse History Search (Ctrl+R) ---

    fun startReverseSearch() {
        val initial = reverseSearchState?.query ?: ""
        val nextStart = if (reverseSearchState != null && reverseSearchState!!.matchHistoryIndex > 0) {
            reverseSearchState!!.matchHistoryIndex - 1
        } else {
            commandHistory.lastIndex
        }
        val matchIdx = findReverseMatch(initial, nextStart)
        reverseSearchState = ReverseSearchState(
            query = initial,
            matchedCommand = if (matchIdx >= 0) commandHistory[matchIdx] else "",
            matchHistoryIndex = matchIdx,
        )
        emitSnapshot()
    }

    fun updateReverseSearchQuery(query: String) {
        val matchIdx = findReverseMatch(query, commandHistory.lastIndex)
        reverseSearchState = ReverseSearchState(
            query = query,
            matchedCommand = if (matchIdx >= 0) commandHistory[matchIdx] else "",
            matchHistoryIndex = matchIdx,
        )
        emitSnapshot()
    }

    fun acceptReverseSearch(executeImmediately: Boolean) {
        val matched = reverseSearchState?.matchedCommand.orEmpty()
        reverseSearchState = null
        if (matched.isNotEmpty()) {
            inputBuffer = matched
            inputCursorPos = matched.length
            if (executeImmediately) {
                submitInput()
                return
            }
        }
        emitSnapshot()
    }

    fun cancelReverseSearch() {
        reverseSearchState = null
        emitSnapshot()
    }

    private fun findReverseMatch(query: String, startIndex: Int): Int {
        if (commandHistory.isEmpty()) return -1
        for (i in startIndex.coerceAtMost(commandHistory.lastIndex) downTo 0) {
            if (query.isEmpty() || commandHistory[i].contains(query, ignoreCase = true)) {
                return i
            }
        }
        return -1
    }

    // --- Submit & Execution ---

    fun submitInput() {
        val raw = inputBuffer
        inputBuffer = ""
        inputCursorPos = 0
        historyBrowseIndex = -1
        savedDraftInput = ""
        tabCompletionHints = emptyList()

        // If a foreground command is running, forward input directly to its stdin
        if (isRunningCommand) {
            buffer.feed("$raw\n")
            emitSnapshot()
            scope.launch {
                try {
                    stdinWriter?.apply {
                        write("$raw\n")
                        flush()
                    }
                } catch (t: Throwable) {
                    buffer.feed("\u001b[1;31mWrite error: ${t.message}\u001b[0m\n")
                    emitSnapshot()
                }
            }
            return
        }

        // Echo authentic prompt + entered command into scrollback
        echoPromptLine(raw)

        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            emitSnapshot()
            return
        }

        // Expand bash history references: !! and !n
        val expanded = expandHistorySyntax(trimmed)
        if (expanded == null) {
            buffer.feed("sh: $trimmed: event not found\n")
            lastExitCode = 1
            emitSnapshot()
            return
        }
        if (expanded != trimmed) {
            buffer.feed("\u001b[90m$expanded\u001b[0m\n")
        }

        recordHistory(expanded)
        executeCommand(expanded)
    }

    fun runDirectCommand(command: String) {
        inputBuffer = command
        inputCursorPos = command.length
        submitInput()
    }

    private fun echoPromptLine(command: String) {
        val short = shortenPath(cwd)
        val exitPrefix = if (lastExitCode != 0) "\u001b[1;31m[$lastExitCode] \u001b[0m" else ""
        buffer.feed("$exitPrefix\u001b[1;32m$userName@$hostName\u001b[0m:\u001b[1;34m$short\u001b[0m$ $command\n")
        emitSnapshot()
    }

    private fun executeCommand(cmd: String) {
        val tokens = cmd.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val head = tokens.firstOrNull() ?: return

        when (head) {
            "clear", "cls" -> {
                buffer.clearScreen()
                lastExitCode = 0
                emitSnapshot()
                return
            }
            "reset" -> {
                buffer.reset()
                lastExitCode = 0
                emitSnapshot()
                return
            }
            "exit", "logout" -> {
                onRequestCloseTab(id)
                return
            }
            "history" -> {
                handleHistoryBuiltin(tokens.drop(1))
                return
            }
            "help" -> {
                printHelp()
                lastExitCode = 0
                emitSnapshot()
                return
            }
            "neofetch", "sysinfo" -> {
                buffer.feed(
                    SysInfoGenerator.buildReport(
                        context = context,
                        user = userName,
                        host = hostName,
                        paletteName = paletteNameProvider(),
                        shellPath = shellPath,
                    )
                )
                lastExitCode = 0
                emitSnapshot()
                return
            }
            "nano", "vi", "vim", "edit" -> {
                val targetArg = tokens.getOrNull(1) ?: "untitled.txt"
                openNanoEditor(targetArg)
                return
            }
        }

        // Enhance plain `ls` / `ll` / `la` commands with authentic ANSI colorization if not piped
        val finalCmd = enhanceLsColorIfApplicable(cmd)

        isRunningCommand = true
        activeCommandLabel = head
        emitSnapshot()

        scope.launch {
            if (process == null || process?.isAlive != true) {
                startShellProcess(preserveCwd = true)
            }
            try {
                // Append hidden OSC 133 completion marker with exit code and PWD
                val payload = "$finalCmd\nprintf '\\033]133;D;%d;%s\\007' \$? \"\$PWD\"\n"
                stdinWriter?.apply {
                    write(payload)
                    flush()
                }
            } catch (t: Throwable) {
                isRunningCommand = false
                activeCommandLabel = ""
                buffer.feed("\u001b[1;31mShell error: ${t.message}\u001b[0m\n")
                emitSnapshot()
            }
        }
    }

    private fun enhanceLsColorIfApplicable(cmd: String): String {
        val trimmed = cmd.trim()
        if (trimmed.contains('|') || trimmed.contains('>') || trimmed.contains(';')) return cmd
        val tokens = trimmed.split(Regex("\\s+"))
        val head = tokens.firstOrNull() ?: return cmd
        if (head !in listOf("ls", "ll", "la", "l")) return cmd

        val expandedCmd = when (head) {
            "ll" -> "ls -la " + tokens.drop(1).joinToString(" ")
            "la" -> "ls -A " + tokens.drop(1).joinToString(" ")
            "l" -> "ls -CF " + tokens.drop(1).joinToString(" ")
            else -> trimmed
        }
        // Use ANSI colorizer in awk while preserving exact toybox ls output format
        val colorizer = """awk '{
          if (match(${'$'}0, /^d/)) print "\033[1;34m" ${'$'}0 "\033[0m";
          else if (match(${'$'}0, /^l/)) print "\033[1;36m" ${'$'}0 "\033[0m";
          else if (match(${'$'}0, /^-[r-][w-]x/)) print "\033[1;32m" ${'$'}0 "\033[0m";
          else if (match(${'$'}0, /\.(tar|gz|zip|tgz|xz|bz2|7z)${'$'}/)) print "\033[1;31m" ${'$'}0 "\033[0m";
          else if (match(${'$'}0, /\.(sh|py|pl|rb)${'$'}/)) print "\033[0;32m" ${'$'}0 "\033[0m";
          else print ${'$'}0;
        }'"""
        // For non-long format, colorize tokens by checking -d / -x using shell
        val hasLongFlag = tokens.drop(1).any { it.startsWith("-") && it.contains('l') } || head == "ll"
        return if (hasLongFlag) {
            "$expandedCmd | $colorizer"
        } else {
            expandedCmd
        }
    }

    private fun handleHistoryBuiltin(args: List<String>) {
        if (args.contains("-c")) {
            commandHistory.clear()
            saveHistory()
            lastExitCode = 0
            emitSnapshot()
            return
        }
        val countArg = args.firstOrNull()?.toIntOrNull()
        val start = if (countArg != null) (commandHistory.size - countArg).coerceAtLeast(0) else 0
        for (i in start until commandHistory.size) {
            buffer.feed(String.format("%5d  %s\n", i + 1, commandHistory[i]))
        }
        lastExitCode = 0
        emitSnapshot()
    }

    private fun expandHistorySyntax(cmd: String): String? {
        if (cmd == "!!") {
            return commandHistory.lastOrNull()
        }
        if (cmd.startsWith("!") && cmd.length > 1) {
            val rest = cmd.substring(1)
            val index = rest.toIntOrNull()
            if (index != null) {
                return commandHistory.getOrNull(index - 1)
            }
            return commandHistory.lastOrNull { it.startsWith(rest) }
        }
        return cmd
    }

    private fun printHelp() {
        val text = """
            \u001b[1;32mTermShell Quick Reference\u001b[0m
            \u001b[90m────────────────────────────────────────────\u001b[0m
            \u001b[1;34mNavigation & Files\u001b[0m
              ls, ll, la, cd, pwd, mkdir, rm, cp, mv, cat, touch, find, tree
            \u001b[1;34mText & Streams\u001b[0m
              grep, sed, awk, head, tail, wc, sort, uniq, cut, tr, diff
            \u001b[1;34mSystem & Network\u001b[0m
              neofetch, uname -a, id, whoami, env, ps, df -h, uptime, ping, ip
            \u001b[1;34mBuilt-in Terminal Tools\u001b[0m
              nano <file>    Full-screen text editor (vi, vim, edit)
              history [-c]   Show or clear command history (!! / !n)
              man <cmd>      Display command usage help
              clear / reset  Clear screen buffer or reset state
              exit           Close current terminal tab
            \u001b[1;34mKeyboard Shortcuts\u001b[0m
              Ctrl+C  Interrupt running command / cancel line
              Ctrl+D  Send EOF / close idle tab
              Ctrl+L  Clear terminal screen
              Ctrl+R  Reverse history search
              Ctrl+A  Jump to start of line   Ctrl+E  End of line
              Ctrl+U  Delete to start         Ctrl+K  Delete to end
              Ctrl+W  Delete previous word    TAB     Autocomplete
        """.trimIndent() + "\n"
        buffer.feed(text.replace("\\u001b", "\u001b"))
    }

    // --- Signals & Controls ---

    fun sendInterrupt() {
        if (editorState != null) {
            closeNanoEditor(force = false)
            return
        }
        if (reverseSearchState != null) {
            cancelReverseSearch()
            return
        }
        if (isRunningCommand) {
            buffer.feed("^C\n")
            isRunningCommand = false
            activeCommandLabel = ""
            lastExitCode = 130
            emitSnapshot()
            scope.launch {
                // Restart the shell process cleanly in the preserved working directory
                startShellProcess(preserveCwd = true)
            }
        } else {
            echoPromptLine("$inputBuffer^C")
            inputBuffer = ""
            inputCursorPos = 0
            tabCompletionHints = emptyList()
            lastExitCode = 130
            emitSnapshot()
        }
    }

    fun sendEof() {
        if (editorState != null) return
        if (isRunningCommand) {
            scope.launch {
                try {
                    stdinWriter?.close()
                } catch (_: Throwable) {
                }
            }
        } else if (inputBuffer.isEmpty()) {
            onRequestCloseTab(id)
        }
    }

    fun clearScreen() {
        buffer.clearScreen()
        emitSnapshot()
    }

    fun resetTerminal() {
        buffer.reset()
        inputBuffer = ""
        inputCursorPos = 0
        isRunningCommand = false
        activeCommandLabel = ""
        lastExitCode = 0
        startShellProcess(preserveCwd = true)
        emitWelcomeBanner()
    }

    // --- Built-in Nano / Vi Full-Screen Editor ---

    fun openNanoEditor(pathArg: String) {
        val resolved = resolvePath(pathArg)
        val file = File(resolved)
        val content = try {
            if (file.exists() && file.isFile) file.readText() else ""
        } catch (t: Throwable) {
            buffer.feed("\u001b[1;31mnano: ${file.name}: ${t.message}\u001b[0m\n")
            lastExitCode = 1
            emitSnapshot()
            return
        }
        val status = if (file.exists()) {
            val lineCount = if (content.isEmpty()) 0 else content.count { it == '\n' } + 1
            "[ Read $lineCount lines ]"
        } else {
            "[ New File ]"
        }
        editorState = NanoEditorState(
            filePath = file.absolutePath,
            displayName = shortenPath(file.absolutePath),
            text = content,
            originalText = content,
            statusMessage = status,
        )
        emitSnapshot()
    }

    fun updateNanoText(newText: String) {
        val cur = editorState ?: return
        editorState = cur.copy(text = newText, statusMessage = "", confirmExitUnsaved = false)
        emitSnapshot()
    }

    fun saveNanoFile() {
        val cur = editorState ?: return
        scope.launch {
            try {
                val file = File(cur.filePath)
                file.parentFile?.mkdirs()
                file.writeText(cur.text)
                val lineCount = if (cur.text.isEmpty()) 0 else cur.text.count { it == '\n' } + 1
                withContext(Dispatchers.Main) {
                    editorState = cur.copy(
                        originalText = cur.text,
                        statusMessage = "[ Wrote $lineCount lines ]",
                        confirmExitUnsaved = false,
                    )
                    emitSnapshot()
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    editorState = cur.copy(statusMessage = "[ Error writing: ${t.message} ]")
                    emitSnapshot()
                }
            }
        }
    }

    fun closeNanoEditor(force: Boolean) {
        val cur = editorState ?: return
        if (!force && cur.isModified && !cur.confirmExitUnsaved) {
            editorState = cur.copy(
                confirmExitUnsaved = true,
                statusMessage = "Save modified buffer? (Y Yes / N No / Cancel)",
            )
            emitSnapshot()
            return
        }
        editorState = null
        lastExitCode = 0
        emitSnapshot()
    }

    fun saveAndCloseNanoEditor() {
        val cur = editorState ?: return
        scope.launch {
            try {
                val file = File(cur.filePath)
                file.parentFile?.mkdirs()
                file.writeText(cur.text)
                withContext(Dispatchers.Main) {
                    editorState = null
                    lastExitCode = 0
                    buffer.feed("\u001b[90m[Saved ${shortenPath(file.absolutePath)}]\u001b[0m\n")
                    emitSnapshot()
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    editorState = cur.copy(statusMessage = "[ Error: ${t.message} ]")
                    emitSnapshot()
                }
            }
        }
    }

    fun toggleNanoHelp() {
        val cur = editorState ?: return
        editorState = cur.copy(showHelpOverlay = !cur.showHelpOverlay)
        emitSnapshot()
    }

    fun toggleNanoSearch() {
        val cur = editorState ?: return
        editorState = cur.copy(showSearchPrompt = !cur.showSearchPrompt)
        emitSnapshot()
    }

    fun updateNanoSearchQuery(q: String) {
        val cur = editorState ?: return
        val count = if (q.isNotBlank()) cur.text.split(q, ignoreCase = true).size - 1 else 0
        editorState = cur.copy(
            searchQuery = q,
            statusMessage = if (q.isNotBlank()) "[ $count match(es) ]" else "",
        )
        emitSnapshot()
    }

    fun nanoCutCurrentLine() {
        val cur = editorState ?: return
        val lines = cur.text.split("\n").toMutableList()
        if (lines.isEmpty()) return
        val removed = lines.removeAt(lines.lastIndex)
        editorState = cur.copy(
            text = lines.joinToString("\n"),
            cutBuffer = removed,
            statusMessage = "[ Cut 1 line ]",
        )
        emitSnapshot()
    }

    fun nanoUncutLine() {
        val cur = editorState ?: return
        if (cur.cutBuffer.isEmpty()) return
        val updated = if (cur.text.isEmpty()) cur.cutBuffer else "${cur.text}\n${cur.cutBuffer}"
        editorState = cur.copy(text = updated, statusMessage = "[ Pasted cut buffer ]")
        emitSnapshot()
    }

    // --- Helpers ---

    fun exportTranscript(): String = buffer.exportPlainText()

    fun shortenPath(path: String): String {
        val home = homeDir.absolutePath
        return when {
            path == home -> "~"
            path.startsWith("$home/") -> "~" + path.removePrefix(home)
            else -> path
        }
    }

    private fun resolvePath(arg: String): String {
        return when {
            arg == "~" -> homeDir.absolutePath
            arg.startsWith("~/") -> File(homeDir, arg.removePrefix("~/")).absolutePath
            arg.startsWith("/") -> File(arg).canonicalPath
            else -> File(cwd, arg).canonicalPath
        }
    }

    private fun recordHistory(cmd: String) {
        if (cmd.isBlank()) return
        if (commandHistory.lastOrNull() != cmd) {
            commandHistory.add(cmd)
            if (commandHistory.size > 500) {
                commandHistory.removeAt(0)
            }
            saveHistory()
        }
    }

    private fun loadHistory() {
        try {
            if (historyFile.exists()) {
                commandHistory.clear()
                historyFile.readLines()
                    .filter { it.isNotBlank() }
                    .takeLast(500)
                    .forEach { commandHistory.add(it) }
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveHistory() {
        scope.launch {
            try {
                historyFile.writeText(commandHistory.joinToString("\n") + "\n")
            } catch (_: Throwable) {
            }
        }
    }

    private fun scheduleEmit() {
        if (emitScheduled) return
        emitScheduled = true
        scope.launch {
            delay(16L) // ~60Hz batch coalescing for high-throughput commands like `cat` or `find /`
            emitScheduled = false
            emitSnapshot()
        }
    }

    private fun emitSnapshot() {
        _snapshot.value = buildSnapshot()
    }

    private fun buildSnapshot(): TabSnapshot {
        val (lines, tail) = buffer.snapshot()
        val short = shortenPath(cwd)
        val tabTitle = when {
            isRunningCommand && activeCommandLabel.isNotBlank() -> activeCommandLabel
            customTitle.isNotBlank() -> customTitle
            else -> short
        }
        return TabSnapshot(
            id = id,
            title = tabTitle,
            cwd = cwd,
            shortCwd = short,
            user = userName,
            host = hostName,
            lastExitCode = lastExitCode,
            isRunningCommand = isRunningCommand,
            activeCommandLabel = activeCommandLabel,
            lines = lines,
            currentLineRuns = tail,
            inputBuffer = inputBuffer,
            inputCursorPos = inputCursorPos,
            editor = editorState,
            reverseSearch = reverseSearchState,
            tabCompletionHints = tabCompletionHints,
        )
    }

    fun dispose() {
        stopProcessOnly()
        scope.cancel()
    }
}
