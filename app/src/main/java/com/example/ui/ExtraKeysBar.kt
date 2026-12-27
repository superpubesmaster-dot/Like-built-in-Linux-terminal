package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTerminalPalette

private data class ExtraKeySpec(
    val label: String,
    val tag: String,
    val isToggleActive: Boolean = false,
    val isAccentText: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Authentic two-row Linux terminal soft-key bar positioned directly above the IME keyboard.
 * Every key preserves >= 48.dp touch target height and width for comfortable thumb typing.
 */
@Composable
fun ExtraKeysBar(
    ctrlActive: Boolean,
    altActive: Boolean,
    isEditorOpen: Boolean,
    onEsc: () -> Unit,
    onTab: () -> Unit,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onInsert: (String) -> Unit,
    onHome: () -> Unit,
    onEnd: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onCtrlC: () -> Unit,
    onCtrlD: () -> Unit,
    onCtrlL: () -> Unit,
    onCtrlR: () -> Unit,
    onSaveNano: () -> Unit,
    onExitNano: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalTerminalPalette.current
    val haptic = LocalHapticFeedback.current

    val topRow = if (isEditorOpen) {
        listOf(
            ExtraKeySpec("ESC", "key_esc") { onEsc() },
            ExtraKeySpec("TAB", "key_tab") { onInsert("  ") },
            ExtraKeySpec("CTRL", "key_ctrl", isToggleActive = ctrlActive) { onToggleCtrl() },
            ExtraKeySpec("^O SAVE", "key_nano_save", isAccentText = true) { onSaveNano() },
            ExtraKeySpec("^X EXIT", "key_nano_exit", isAccentText = true) { onExitNano() },
            ExtraKeySpec("|", "key_pipe") { onInsert("|") },
            ExtraKeySpec("/", "key_slash") { onInsert("/") },
        )
    } else {
        listOf(
            ExtraKeySpec("ESC", "key_esc") { onEsc() },
            ExtraKeySpec("/", "key_slash") { onInsert("/") },
            ExtraKeySpec("-", "key_dash") { onInsert("-") },
            ExtraKeySpec("|", "key_pipe") { onInsert("|") },
            ExtraKeySpec("~", "key_tilde") { onInsert("~") },
            ExtraKeySpec("HOME", "key_home") { onHome() },
            ExtraKeySpec("↑", "key_up") { onUp() },
            ExtraKeySpec("END", "key_end") { onEnd() },
            ExtraKeySpec("^R", "key_ctrl_r") { onCtrlR() },
        )
    }

    val bottomRow = if (isEditorOpen) {
        listOf(
            ExtraKeySpec("{", "key_lbrace") { onInsert("{") },
            ExtraKeySpec("}", "key_rbrace") { onInsert("}") },
            ExtraKeySpec("[", "key_lbracket") { onInsert("[") },
            ExtraKeySpec("]", "key_rbracket") { onInsert("]") },
            ExtraKeySpec("=", "key_eq") { onInsert("=") },
            ExtraKeySpec("\"", "key_quote") { onInsert("\"") },
            ExtraKeySpec("$", "key_dollar") { onInsert("$") },
            ExtraKeySpec("_", "key_under") { onInsert("_") },
        )
    } else {
        listOf(
            ExtraKeySpec("TAB", "key_tab") { onTab() },
            ExtraKeySpec("CTRL", "key_ctrl", isToggleActive = ctrlActive) { onToggleCtrl() },
            ExtraKeySpec("ALT", "key_alt", isToggleActive = altActive) { onToggleAlt() },
            ExtraKeySpec("^C", "key_ctrl_c", isAccentText = true) { onCtrlC() },
            ExtraKeySpec("^D", "key_ctrl_d") { onCtrlD() },
            ExtraKeySpec("←", "key_left") { onLeft() },
            ExtraKeySpec("↓", "key_down") { onDown() },
            ExtraKeySpec("→", "key_right") { onRight() },
            ExtraKeySpec("^L", "key_ctrl_l") { onCtrlL() },
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.chromeBackground),
    ) {
        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
        ExtraKeyRow(keys = topRow, onTap = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            it.onClick()
        })
        ExtraKeyRow(keys = bottomRow, onTap = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            it.onClick()
        })
    }
}

@Composable
private fun ExtraKeyRow(
    keys: List<ExtraKeySpec>,
    onTap: (ExtraKeySpec) -> Unit,
) {
    val palette = LocalTerminalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { key ->
            val bg = if (key.isToggleActive) palette.accent else palette.chromeBackground
            val fg = when {
                key.isToggleActive -> palette.chromeBackground
                key.isAccentText -> palette.accent
                else -> palette.foreground
            }
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .clickable { onTap(key) }
                    .padding(horizontal = 10.dp)
                    .testTag(key.tag),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = key.label,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (key.isToggleActive || key.isAccentText) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}
