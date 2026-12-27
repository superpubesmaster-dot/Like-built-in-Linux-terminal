package com.example.terminal

import java.io.File

data class CompletionResult(
    val updatedInput: String,
    val updatedCursor: Int,
    val candidates: List<String>,
)

/**
 * Bash-style tab completion engine scanning commands on PATH, shell builtins, aliases, and paths in PWD.
 */
object ShellCompleter {
    private val builtinsAndHelpers = listOf(
        "alias", "awk", "basename", "cat", "cd", "chmod", "clear", "cmp", "cp", "cut",
        "date", "df", "diff", "dirname", "du", "echo", "edit", "env", "exit", "export",
        "false", "find", "free", "getprop", "grep", "gunzip", "gzip", "head", "help",
        "hexdump", "history", "hostname", "id", "ip", "kill", "la", "ll", "ln", "ls",
        "man", "md5sum", "mkdir", "mv", "nano", "neofetch", "od", "ping", "printenv",
        "printf", "ps", "pwd", "read", "readlink", "realpath", "reset", "rm", "rmdir",
        "sed", "seq", "sh", "sha256sum", "sleep", "sort", "stat", "strings", "sysinfo",
        "tail", "tar", "test", "touch", "tr", "tree", "true", "uname", "uniq", "uptime",
        "vi", "vim", "wc", "which", "whoami",
    )

    fun complete(
        input: String,
        cursorPos: Int,
        cwd: String,
        homeDir: String,
        pathEnv: String,
    ): CompletionResult {
        val safeCursor = cursorPos.coerceIn(0, input.length)
        val before = input.substring(0, safeCursor)
        val after = input.substring(safeCursor)

        // Find token start (split on whitespace or pipe/semicolon/&&)
        val tokenStart = before.lastIndexOfAny(charArrayOf(' ', '\t', '|', ';', '&')).let {
            if (it < 0) 0 else it + 1
        }
        val token = before.substring(tokenStart)
        val prefixBeforeToken = before.substring(0, tokenStart)
        val isCommandPosition = prefixBeforeToken.isBlank() ||
            prefixBeforeToken.trimEnd().endsWith("|") ||
            prefixBeforeToken.trimEnd().endsWith(";") ||
            prefixBeforeToken.trimEnd().endsWith("&&")

        val matches = if (isCommandPosition && !token.contains('/')) {
            completeCommand(token, pathEnv)
        } else {
            completePath(token, cwd, homeDir)
        }

        if (matches.isEmpty()) {
            return CompletionResult(input, safeCursor, emptyList())
        }

        if (matches.size == 1) {
            val single = matches[0]
            val suffix = if (single.endsWith("/")) "" else " "
            val newBefore = prefixBeforeToken + single + suffix
            return CompletionResult(
                updatedInput = newBefore + after,
                updatedCursor = newBefore.length,
                candidates = emptyList(),
            )
        }

        val common = longestCommonPrefix(matches)
        return if (common.length > token.length) {
            val newBefore = prefixBeforeToken + common
            CompletionResult(
                updatedInput = newBefore + after,
                updatedCursor = newBefore.length,
                candidates = matches.sorted(),
            )
        } else {
            CompletionResult(
                updatedInput = input,
                updatedCursor = safeCursor,
                candidates = matches.sorted(),
            )
        }
    }

    private fun completeCommand(prefix: String, pathEnv: String): List<String> {
        val set = LinkedHashSet<String>()
        for (b in builtinsAndHelpers) {
            if (b.startsWith(prefix)) set.add(b)
        }
        for (dirPath in pathEnv.split(':')) {
            if (dirPath.isBlank()) continue
            val dir = File(dirPath)
            if (dir.isDirectory && dir.canRead()) {
                val entries = dir.listFiles() ?: continue
                for (f in entries) {
                    if (f.name.startsWith(prefix) && f.canExecute()) {
                        set.add(f.name)
                    }
                }
            }
        }
        return set.toList().sorted()
    }

    private fun completePath(token: String, cwd: String, homeDir: String): List<String> {
        val expanded = when {
            token == "~" -> "$homeDir/"
            token.startsWith("~/") -> homeDir + token.substring(1)
            else -> token
        }
        val useTildePrefix = token.startsWith("~/") || token == "~"
        val slashIndex = expanded.lastIndexOf('/')

        val dirPartRaw: String
        val namePrefix: String
        val displayDirPrefix: String

        if (slashIndex >= 0) {
            dirPartRaw = expanded.substring(0, slashIndex + 1)
            namePrefix = expanded.substring(slashIndex + 1)
            displayDirPrefix = when {
                useTildePrefix && dirPartRaw.startsWith(homeDir) ->
                    "~" + dirPartRaw.removePrefix(homeDir)
                else -> dirPartRaw
            }
        } else {
            dirPartRaw = ""
            namePrefix = expanded
            displayDirPrefix = ""
        }

        val searchDir = when {
            dirPartRaw.startsWith("/") -> File(dirPartRaw)
            dirPartRaw.isNotEmpty() -> File(cwd, dirPartRaw)
            else -> File(cwd)
        }

        if (!searchDir.isDirectory || !searchDir.canRead()) return emptyList()
        val entries = searchDir.listFiles() ?: return emptyList()

        return entries
            .asSequence()
            .filter { f ->
                val matchesName = f.name.startsWith(namePrefix)
                val showHidden = namePrefix.startsWith(".") || !f.name.startsWith(".")
                matchesName && showHidden
            }
            .map { f ->
                displayDirPrefix + f.name + if (f.isDirectory) "/" else ""
            }
            .toList()
            .sorted()
    }

    private fun longestCommonPrefix(items: List<String>): String {
        if (items.isEmpty()) return ""
        var prefix = items[0]
        for (i in 1 until items.size) {
            val s = items[i]
            val limit = minOf(prefix.length, s.length)
            var j = 0
            while (j < limit && prefix[j] == s[j]) j++
            prefix = prefix.substring(0, j)
            if (prefix.isEmpty()) return ""
        }
        return prefix
    }
}
