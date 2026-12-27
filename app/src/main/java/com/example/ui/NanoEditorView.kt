package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.terminal.NanoEditorState
import com.example.ui.theme.LocalTerminalPalette

/**
 * Full-screen GNU nano-style terminal text editor operating directly on real files in the sandbox.
 */
@Composable
fun NanoEditorView(
    state: NanoEditorState,
    fontFamily: FontFamily,
    fontSizeSp: Float,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onExit: () -> Unit,
    onSaveAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onToggleHelp: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCutLine: () -> Unit,
    onUncutLine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalTerminalPalette.current
    val lineCount = if (state.text.isEmpty()) 1 else state.text.count { it == '\n' } + 1

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        // Authentic inverse nano header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.foreground)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "GNU nano 7.2",
                fontFamily = fontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = palette.background,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = state.displayName,
                fontFamily = fontFamily,
                fontSize = 13.sp,
                color = palette.background,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (state.isModified) "Modified" else "        ",
                fontFamily = fontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = palette.background,
            )
        }

        // Main editable buffer with line number gutter
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            if (state.showHelpOverlay) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Main nano help text",
                        fontFamily = fontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                    )
                    Text(
                        text = buildString {
                            appendLine("^G  Display this help text")
                            appendLine("^O  Write the current buffer to disk")
                            appendLine("^X  Close buffer and return to shell")
                            appendLine("^W  Search for text inside buffer")
                            appendLine("^K  Cut the last line into cut buffer")
                            appendLine("^U  Uncut (paste) the cut buffer")
                        },
                        fontFamily = fontFamily,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.45f).sp,
                        color = palette.foreground,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    // Line number gutter
                    Column(
                        modifier = Modifier
                            .width(34.dp)
                            .padding(end = 6.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        for (n in 1..lineCount) {
                            Text(
                                text = "$n",
                                fontFamily = fontFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.4f).sp,
                                color = palette.foregroundMuted.copy(alpha = 0.6f),
                            )
                        }
                    }
                    BasicTextField(
                        value = state.text,
                        onValueChange = onTextChange,
                        textStyle = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.4f).sp,
                            color = palette.foreground,
                        ),
                        cursorBrush = SolidColor(palette.cursor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("nano_editor_field"),
                    )
                }
            }
        }

        // Optional inline search bar
        if (state.showSearchPrompt) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Search: ",
                    fontFamily = fontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = 13.sp,
                        color = palette.foreground,
                    ),
                    cursorBrush = SolidColor(palette.cursor),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Status message bar / unsaved prompt
        if (state.confirmExitUnsaved) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.foreground)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Save changes?",
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.background,
                    modifier = Modifier.weight(1f),
                )
                NanoConfirmAction("Y Save", "nano_confirm_yes") { onSaveAndExit() }
                NanoConfirmAction("N Discard", "nano_confirm_no") { onDiscardAndExit() }
            }
        } else if (state.statusMessage.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.chromeBackground)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.statusMessage,
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    color = palette.foreground,
                )
            }
        }

        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)

        // Authentic 2-row nano shortcut bar with 48dp accessible hit targets
        Row(modifier = Modifier.fillMaxWidth().background(palette.chromeBackground)) {
            NanoShortcutCell("^G", "Help", "nano_btn_help", Modifier.weight(1f)) { onToggleHelp() }
            NanoShortcutCell("^O", "Write Out", "nano_btn_save", Modifier.weight(1f)) { onSave() }
            NanoShortcutCell("^W", "Where Is", "nano_btn_find", Modifier.weight(1f)) { onToggleSearch() }
        }
        Row(modifier = Modifier.fillMaxWidth().background(palette.chromeBackground)) {
            NanoShortcutCell("^X", "Exit", "nano_btn_exit", Modifier.weight(1f)) { onExit() }
            NanoShortcutCell("^K", "Cut", "nano_btn_cut", Modifier.weight(1f)) { onCutLine() }
            NanoShortcutCell("^U", "Paste", "nano_btn_uncut", Modifier.weight(1f)) { onUncutLine() }
        }
    }
}

@Composable
private fun NanoShortcutCell(
    keyLabel: String,
    actionLabel: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    Row(
        modifier = modifier
            .height(48.dp)
            .clickable { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .background(palette.foreground)
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(
                text = keyLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = palette.background,
            )
        }
        Text(
            text = actionLabel,
            fontSize = 12.sp,
            color = palette.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NanoConfirmAction(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable { onClick() }
            .padding(horizontal = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.background,
        )
    }
}
