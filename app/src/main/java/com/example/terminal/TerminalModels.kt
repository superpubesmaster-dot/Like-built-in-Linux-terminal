package com.example.terminal

/**
 * Pure Kotlin representation of ANSI terminal colors (zero Android dependencies for fast testing).
 */
sealed class TermColor {
    data object Default : TermColor()
    data class Indexed(val index: Int) : TermColor() // 0..255
    data class Rgb(val r: Int, val g: Int, val b: Int) : TermColor()
}

data class TermTextStyle(
    val fg: TermColor = TermColor.Default,
    val bg: TermColor = TermColor.Default,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val reverse: Boolean = false,
    val hidden: Boolean = false,
) {
    companion object {
        val Default = TermTextStyle()
    }
}

data class StyledRun(
    val text: String,
    val style: TermTextStyle = TermTextStyle.Default,
)

data class TerminalLine(
    val id: Long,
    val runs: List<StyledRun>,
) {
    val plainText: String
        get() = buildString(runs.sumOf { it.text.length }) {
            for (r in runs) append(r.text)
        }
}

enum class CursorStyle(val id: String, val label: String) {
    BLOCK("block", "Block"),
    UNDERLINE("underline", "Underline"),
    BAR("bar", "Bar"),
    ;

    companion object {
        fun fromId(id: String): CursorStyle = entries.find { it.id == id } ?: BLOCK
    }
}

enum class TerminalFont(val id: String, val label: String) {
    UBUNTU_MONO("ubuntu_mono", "Ubuntu Mono"),
    JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono"),
    ;

    companion object {
        fun fromId(id: String): TerminalFont = entries.find { it.id == id } ?: UBUNTU_MONO
    }
}

data class TerminalSettings(
    val paletteId: String = "adwaita",
    val font: TerminalFont = TerminalFont.UBUNTU_MONO,
    val fontSizeSp: Float = 13f,
    val cursorStyle: CursorStyle = CursorStyle.BLOCK,
    val cursorBlink: Boolean = true,
    val wordWrap: Boolean = true,
    val showExtraKeys: Boolean = true,
    val hapticBell: Boolean = true,
    val scrollbackLimit: Int = 3000,
    val showExitCodeInPrompt: Boolean = true,
)

data class TabSnapshot(
    val id: String,
    val title: String,
    val cwd: String,
    val shortCwd: String,
    val user: String,
    val host: String,
    val lastExitCode: Int,
    val isRunningCommand: Boolean,
    val activeCommandLabel: String,
    val lines: List<TerminalLine>,
    val currentLineRuns: List<StyledRun>,
    val inputBuffer: String,
    val inputCursorPos: Int,
    val editor: NanoEditorState? = null,
    val reverseSearch: ReverseSearchState? = null,
    val tabCompletionHints: List<String> = emptyList(),
)

data class NanoEditorState(
    val filePath: String,
    val displayName: String,
    val text: String,
    val originalText: String,
    val statusMessage: String = "",
    val cutBuffer: String = "",
    val showHelpOverlay: Boolean = false,
    val confirmExitUnsaved: Boolean = false,
    val searchQuery: String = "",
    val showSearchPrompt: Boolean = false,
) {
    val isModified: Boolean get() = text != originalText
}

data class ReverseSearchState(
    val query: String = "",
    val matchedCommand: String = "",
    val matchHistoryIndex: Int = -1,
)

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val isExecutable: Boolean,
    val isHidden: Boolean,
    val sizeBytes: Long,
    val permissions: String,
)
