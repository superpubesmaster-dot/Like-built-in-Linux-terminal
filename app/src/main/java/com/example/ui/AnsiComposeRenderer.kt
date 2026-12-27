package com.example.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.terminal.StyledRun
import com.example.terminal.TermColor
import com.example.ui.theme.TerminalPalette

/**
 * Resolves ANSI 16-color, xterm-256color, and 24-bit TrueColor values to Compose [Color],
 * and converts terminal [StyledRun] lists to [AnnotatedString] with optional search highlights.
 */
object AnsiComposeRenderer {
    fun resolveColor(color: TermColor, palette: TerminalPalette, isForeground: Boolean): Color {
        return when (color) {
            TermColor.Default -> if (isForeground) palette.foreground else Color.Unspecified
            is TermColor.Indexed -> resolve256Color(color.index, palette)
            is TermColor.Rgb -> Color(color.r, color.g, color.b)
        }
    }

    private fun resolve256Color(index: Int, palette: TerminalPalette): Color {
        val i = index.coerceIn(0, 255)
        if (i < 16) return palette.ansi[i]
        if (i < 232) {
            // 6x6x6 color cube
            val c = i - 16
            val r = c / 36
            val g = (c % 36) / 6
            val b = c % 6
            val levels = intArrayOf(0, 95, 135, 175, 215, 255)
            return Color(levels[r], levels[g], levels[b])
        }
        // 24-step grayscale ramp (232..255)
        val gray = 8 + (i - 232) * 10
        return Color(gray, gray, gray)
    }

    fun toAnnotatedString(
        runs: List<StyledRun>,
        palette: TerminalPalette,
        searchQuery: String = "",
        isActiveMatchLine: Boolean = false,
    ): AnnotatedString {
        return buildAnnotatedString {
            for (run in runs) {
                val style = run.style
                var fg = resolveColor(style.fg, palette, isForeground = true)
                var bg = resolveColor(style.bg, palette, isForeground = false)

                if (style.reverse) {
                    val tmpFg = if (bg == Color.Unspecified) palette.background else bg
                    val tmpBg = if (fg == Color.Unspecified) palette.foreground else fg
                    fg = tmpFg
                    bg = tmpBg
                }
                if (style.bold && style.fg is TermColor.Indexed && style.fg.index in 0..7) {
                    // Authentic bold-as-bright behavior
                    fg = palette.ansi[style.fg.index + 8]
                }
                if (style.dim) {
                    fg = fg.copy(alpha = fg.alpha * 0.62f)
                }
                if (style.hidden) {
                    fg = Color.Transparent
                }

                val decoration = when {
                    style.underline && style.strikethrough -> TextDecoration.combine(
                        listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                    )
                    style.underline -> TextDecoration.Underline
                    style.strikethrough -> TextDecoration.LineThrough
                    else -> TextDecoration.None
                }

                val start = length
                append(run.text)
                addStyle(
                    SpanStyle(
                        color = fg,
                        background = bg,
                        fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = decoration,
                    ),
                    start = start,
                    end = length,
                )
            }

            if (searchQuery.isNotBlank()) {
                val plain = toString()
                var from = 0
                while (from < plain.length) {
                    val idx = plain.indexOf(searchQuery, startIndex = from, ignoreCase = true)
                    if (idx < 0) break
                    val highlightBg = if (isActiveMatchLine) palette.accent else palette.ansi[3]
                    val highlightFg = palette.chromeBackground
                    addStyle(
                        SpanStyle(
                            background = highlightBg,
                            color = highlightFg,
                            fontWeight = FontWeight.Bold,
                        ),
                        start = idx,
                        end = idx + searchQuery.length,
                    )
                    from = idx + searchQuery.length
                }
            }
        }
    }
}
