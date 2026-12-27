package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Full 16-color ANSI palette + terminal chrome tokens for authentic Linux terminal themes.
 */
data class TerminalPalette(
    val id: String,
    val displayName: String,
    val background: Color,
    val chromeBackground: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val foreground: Color,
    val foregroundMuted: Color,
    val cursor: Color,
    val selectionBackground: Color,
    val accent: Color,
    val promptUser: Color,
    val promptPath: Color,
    val promptError: Color,
    val ansi: List<Color>, // 0..7 normal, 8..15 bright
)

object TerminalPalettes {
    val AdwaitaDark = TerminalPalette(
        id = "adwaita",
        displayName = "Adwaita Dark",
        background = Color(0xFF1E1E1E),
        chromeBackground = Color(0xFF141414),
        surfaceElevated = Color(0xFF282828),
        borderSubtle = Color(0xFF333333),
        foreground = Color(0xFFEEEEEC),
        foregroundMuted = Color(0xFF9A9996),
        cursor = Color(0xFF6AE06A),
        selectionBackground = Color(0xFF3584E4).copy(alpha = 0.38f),
        accent = Color(0xFF6AE06A),
        promptUser = Color(0xFF8AE234),
        promptPath = Color(0xFF729FCF),
        promptError = Color(0xFFEF5350),
        ansi = listOf(
            Color(0xFF2E3436), // 0 Black
            Color(0xFFCC0000), // 1 Red
            Color(0xFF4E9A06), // 2 Green
            Color(0xFFC4A000), // 3 Yellow
            Color(0xFF3465A4), // 4 Blue
            Color(0xFF75507B), // 5 Magenta
            Color(0xFF06989A), // 6 Cyan
            Color(0xFFD3D7CF), // 7 White
            Color(0xFF555753), // 8 Bright Black
            Color(0xFFEF2929), // 9 Bright Red
            Color(0xFF8AE234), // 10 Bright Green
            Color(0xFFFCE94F), // 11 Bright Yellow
            Color(0xFF729FCF), // 12 Bright Blue
            Color(0xFFAD7FA8), // 13 Bright Magenta
            Color(0xFF34E2E2), // 14 Bright Cyan
            Color(0xFFEEEEEC), // 15 Bright White
        ),
    )

    val UbuntuAubergine = TerminalPalette(
        id = "ubuntu",
        displayName = "Ubuntu",
        background = Color(0xFF300A24),
        chromeBackground = Color(0xFF210718),
        surfaceElevated = Color(0xFF3E1230),
        borderSubtle = Color(0xFF532144),
        foreground = Color(0xFFEEEEEC),
        foregroundMuted = Color(0xFFBBA3B3),
        cursor = Color(0xFFEEEEEC),
        selectionBackground = Color(0xFFE95420).copy(alpha = 0.40f),
        accent = Color(0xFFE95420),
        promptUser = Color(0xFF8AE234),
        promptPath = Color(0xFF729FCF),
        promptError = Color(0xFFFF6E6E),
        ansi = listOf(
            Color(0xFF171421),
            Color(0xFFC01C28),
            Color(0xFF26A269),
            Color(0xFFA2734C),
            Color(0xFF12488B),
            Color(0xFFA347BA),
            Color(0xFF2AA1B3),
            Color(0xFFD0CFCC),
            Color(0xFF5E5C64),
            Color(0xFFF66151),
            Color(0xFF33D17A),
            Color(0xFFE9AD0C),
            Color(0xFF2A7BDE),
            Color(0xFFC061CB),
            Color(0xFF33C7DE),
            Color(0xFFFFFFFF),
        ),
    )

    val SolarizedDark = TerminalPalette(
        id = "solarized",
        displayName = "Solarized",
        background = Color(0xFF002B36),
        chromeBackground = Color(0xFF001F27),
        surfaceElevated = Color(0xFF073642),
        borderSubtle = Color(0xFF164A57),
        foreground = Color(0xFF93A1A1),
        foregroundMuted = Color(0xFF657B83),
        cursor = Color(0xFF93A1A1),
        selectionBackground = Color(0xFF268BD2).copy(alpha = 0.35f),
        accent = Color(0xFF2AA198),
        promptUser = Color(0xFF859900),
        promptPath = Color(0xFF268BD2),
        promptError = Color(0xFFDC322F),
        ansi = listOf(
            Color(0xFF073642),
            Color(0xFFDC322F),
            Color(0xFF859900),
            Color(0xFFB58900),
            Color(0xFF268BD2),
            Color(0xFFD33682),
            Color(0xFF2AA198),
            Color(0xFFEEE8D5),
            Color(0xFF586E75),
            Color(0xFFCB4B16),
            Color(0xFF7B9E00),
            Color(0xFF93A1A1),
            Color(0xFF66B2FF),
            Color(0xFF6C71C4),
            Color(0xFF47C7BE),
            Color(0xFFFDF6E3),
        ),
    )

    val GruvboxDark = TerminalPalette(
        id = "gruvbox",
        displayName = "Gruvbox",
        background = Color(0xFF282828),
        chromeBackground = Color(0xFF1D2021),
        surfaceElevated = Color(0xFF32302F),
        borderSubtle = Color(0xFF504945),
        foreground = Color(0xFFEBDBB2),
        foregroundMuted = Color(0xFFA89984),
        cursor = Color(0xFFEBDBB2),
        selectionBackground = Color(0xFFD79921).copy(alpha = 0.35f),
        accent = Color(0xFFFE8019),
        promptUser = Color(0xFFB8BB26),
        promptPath = Color(0xFF83A598),
        promptError = Color(0xFFFB4934),
        ansi = listOf(
            Color(0xFF282828),
            Color(0xFFCC241D),
            Color(0xFF98971A),
            Color(0xFFD79921),
            Color(0xFF458588),
            Color(0xFFB16286),
            Color(0xFF689D6A),
            Color(0xFFA89984),
            Color(0xFF928374),
            Color(0xFFFB4934),
            Color(0xFFB8BB26),
            Color(0xFFFABD2F),
            Color(0xFF83A598),
            Color(0xFFD3869B),
            Color(0xFF8EC07C),
            Color(0xFFEBDBB2),
        ),
    )

    val Dracula = TerminalPalette(
        id = "dracula",
        displayName = "Dracula",
        background = Color(0xFF282A36),
        chromeBackground = Color(0xFF1E1F29),
        surfaceElevated = Color(0xFF343746),
        borderSubtle = Color(0xFF44475A),
        foreground = Color(0xFFF8F8F2),
        foregroundMuted = Color(0xFF9EA5C9),
        cursor = Color(0xFFF8F8F2),
        selectionBackground = Color(0xFF44475A),
        accent = Color(0xFF50FA7B),
        promptUser = Color(0xFF50FA7B),
        promptPath = Color(0xFF8BE9FD),
        promptError = Color(0xFFFF5555),
        ansi = listOf(
            Color(0xFF21222C),
            Color(0xFFFF5555),
            Color(0xFF50FA7B),
            Color(0xFFF1FA8C),
            Color(0xFFBD93F9),
            Color(0xFFFF79C6),
            Color(0xFF8BE9FD),
            Color(0xFFF8F8F2),
            Color(0xFF6272A4),
            Color(0xFFFF6E6E),
            Color(0xFF69FF94),
            Color(0xFFFFFFA5),
            Color(0xFFD6ACFF),
            Color(0xFFFF92DF),
            Color(0xFFA4FFFF),
            Color(0xFFFFFFFF),
        ),
    )

    val VgaConsole = TerminalPalette(
        id = "vga",
        displayName = "TTY Green",
        background = Color(0xFF0A0C0A),
        chromeBackground = Color(0xFF050605),
        surfaceElevated = Color(0xFF131913),
        borderSubtle = Color(0xFF1F2F1F),
        foreground = Color(0xFF4ADE80),
        foregroundMuted = Color(0xFF2E8B57),
        cursor = Color(0xFF4ADE80),
        selectionBackground = Color(0xFF22C55E).copy(alpha = 0.35f),
        accent = Color(0xFF4ADE80),
        promptUser = Color(0xFF86EFAC),
        promptPath = Color(0xFF38BDF8),
        promptError = Color(0xFFF87171),
        ansi = listOf(
            Color(0xFF111111),
            Color(0xFFCC3333),
            Color(0xFF22C55E),
            Color(0xFFCA8A04),
            Color(0xFF2563EB),
            Color(0xFF9333EA),
            Color(0xFF06B6D4),
            Color(0xFFBBF7D0),
            Color(0xFF4B5563),
            Color(0xFFF87171),
            Color(0xFF4ADE80),
            Color(0xFFFDE047),
            Color(0xFF60A5FA),
            Color(0xFFC084FC),
            Color(0xFF67E8F9),
            Color(0xFFF0FDF4),
        ),
    )

    val all: List<TerminalPalette> = listOf(
        AdwaitaDark,
        UbuntuAubergine,
        SolarizedDark,
        GruvboxDark,
        Dracula,
        VgaConsole,
    )

    fun byId(id: String): TerminalPalette = all.find { it.id == id } ?: AdwaitaDark
}
