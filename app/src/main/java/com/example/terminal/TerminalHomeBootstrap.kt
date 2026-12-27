package com.example.terminal

import android.content.Context
import java.io.File
import java.nio.file.Files

object TerminalHomeBootstrap {
    fun ensureHomeInitialized(context: Context, forceResetDotfiles: Boolean = false): File {
        val homeDir = File(context.filesDir, "home")
        val tmpDir = File(context.cacheDir, "tmp")
        homeDir.mkdirs()
        tmpDir.mkdirs()

        // Standard Linux home subdirectories
        listOf("Documents", "Downloads", "scripts").forEach { sub ->
            File(homeDir, sub).mkdirs()
        }

        val shrcFile = File(homeDir, ".shrc")
        if (!shrcFile.exists() || forceResetDotfiles) {
            shrcFile.writeText(DEFAULT_SHRC)
        }

        val bashrcFile = File(homeDir, ".bashrc")
        if (!bashrcFile.exists() || forceResetDotfiles) {
            bashrcFile.writeText(
                """
                # ~/.bashrc: executed by interactive shells.
                [ -f "${'$'}HOME/.shrc" ] && . "${'$'}HOME/.shrc"
                """.trimIndent() + "\n"
            )
        }

        val profileFile = File(homeDir, ".profile")
        if (!profileFile.exists() || forceResetDotfiles) {
            profileFile.writeText(
                """
                # ~/.profile: executed by login shells.
                export EDITOR=nano
                export PAGER=cat
                export TERM=xterm-256color
                export COLORTERM=truecolor
                [ -f "${'$'}HOME/.shrc" ] && . "${'$'}HOME/.shrc"
                """.trimIndent() + "\n"
            )
        }

        val historyFile = File(homeDir, ".bash_history")
        if (!historyFile.exists()) {
            historyFile.writeText("")
        }

        val readmeFile = File(homeDir, "README.md")
        if (!readmeFile.exists() || forceResetDotfiles) {
            readmeFile.writeText(
                """
                # TermShell Home Directory

                This is your persistent Linux-compatible home directory (`~`).
                Standard shell commands run directly via `/system/bin/sh`.

                Useful built-ins:
                - `ls`, `ll`, `la`     Colorized directory listings
                - `nano <file>`        Full-screen terminal text editor (`vi`/`vim` also open it)
                - `neofetch`           System and device summary
                - `tree [dir]`         Directory tree listing
                - `man <cmd>`          Command help reference
                - `history` / `!!`     Persisted command history
                - `clear` / `reset`    Clear screen or reset terminal state
                - `Ctrl+R`             Reverse history search
                - `TAB`                Command and path autocompletion
                """.trimIndent() + "\n"
            )
        }

        val sampleScript = File(homeDir, "scripts/hello.sh")
        if (!sampleScript.exists()) {
            sampleScript.writeText(
                """
                #!/system/bin/sh
                printf '\033[1;32mHello from TermShell!\033[0m\n'
                printf 'Kernel: %s\n' "${'$'}(uname -sr)"
                printf 'Working dir: %s\n' "${'$'}PWD"
                """.trimIndent() + "\n"
            )
            sampleScript.setExecutable(true, false)
        }

        return homeDir
    }

    fun listDirectory(dirPath: String, showHidden: Boolean = true): List<FileEntry> {
        val dir = File(dirPath)
        if (!dir.isDirectory || !dir.canRead()) return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        return files
            .asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { file ->
                val isSym = try {
                    Files.isSymbolicLink(file.toPath())
                } catch (_: Throwable) {
                    false
                }
                val perms = buildPermissionString(file, isSym)
                FileEntry(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = file.isDirectory,
                    isSymlink = isSym,
                    isExecutable = !file.isDirectory && file.canExecute(),
                    isHidden = file.name.startsWith("."),
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    permissions = perms,
                )
            }
            .sortedWith(compareByDescending<FileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            .toList()
    }

    private fun buildPermissionString(file: File, isSymlink: Boolean): String {
        val type = when {
            isSymlink -> 'l'
            file.isDirectory -> 'd'
            else -> '-'
        }
        val r = if (file.canRead()) 'r' else '-'
        val w = if (file.canWrite()) 'w' else '-'
        val x = if (file.canExecute()) 'x' else '-'
        return "$type$r$w$x------"
    }

    fun formatByteSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "${bytes}B"
            bytes < 1024L * 1024L -> String.format("%.1fK", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format("%.1fM", bytes / (1024.0 * 1024.0))
            else -> String.format("%.2fG", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private val DEFAULT_SHRC = """
        # ~/.shrc - TermShell interactive shell configuration
        alias ..='cd ..'
        alias ...='cd ../..'
        alias ll='ls -la'
        alias la='ls -A'
        alias l='ls -CF'
        alias cls='clear'
        alias md='mkdir -p'
        alias rd='rmdir'
        alias grep='grep -n'
        alias sysinfo='neofetch'

        # Lightweight POSIX tree helper
        tree() {
          _root="${'$'}{1:-.}"
          find "${'$'}_root" -maxdepth 3 2>/dev/null | sort | awk -F/ '
            {
              indent = "";
              for (i = 2; i < NF; i++) indent = indent "│   ";
              if (NF > 1) print indent "├── " ${'$'}NF;
              else print ${'$'}0;
            }
          '
        }

        # Lightweight man fallback using --help
        man() {
          if [ -z "${'$'}1" ]; then
            echo "What manual page do you want?"
            return 1
          fi
          if "${'$'}1" --help >/dev/null 2>&1; then
            "${'$'}1" --help 2>&1
          elif toybox help "${'$'}1" >/dev/null 2>&1; then
            toybox help "${'$'}1" 2>&1
          else
            echo "No manual entry for ${'$'}1"
            return 16
          fi
        }

        mkcd() {
          mkdir -p "${'$'}1" && cd "${'$'}1"
        }
    """.trimIndent() + "\n"
}
