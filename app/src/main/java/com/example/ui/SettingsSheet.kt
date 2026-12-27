package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.terminal.CursorStyle
import com.example.terminal.TerminalFont
import com.example.terminal.TerminalSettings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTerminalPalette
import com.example.ui.theme.TerminalPalette
import com.example.ui.theme.TerminalPalettes
import com.example.ui.theme.UbuntuMonoFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    settings: TerminalSettings,
    onDismiss: () -> Unit,
    onSelectPalette: (String) -> Unit,
    onSelectFont: (TerminalFont) -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onSelectCursorStyle: (CursorStyle) -> Unit,
    onToggleCursorBlink: (Boolean) -> Unit,
    onToggleWordWrap: (Boolean) -> Unit,
    onToggleExtraKeys: (Boolean) -> Unit,
    onToggleHapticBell: (Boolean) -> Unit,
    onToggleExitCode: (Boolean) -> Unit,
    onSelectScrollback: (Int) -> Unit,
    onRestoreDotfiles: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.chromeBackground,
        contentColor = palette.foreground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.preferences_title),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = palette.foreground,
            )

            // Color schemes grid
            SectionHeader("COLOR SCHEME")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TerminalPalettes.all.forEach { scheme ->
                    PaletteSwatchCard(
                        scheme = scheme,
                        selected = scheme.id == settings.paletteId,
                        onClick = { onSelectPalette(scheme.id) },
                        modifier = Modifier.fillMaxWidth(0.47f),
                    )
                }
            }

            HorizontalDivider(color = palette.borderSubtle)

            // Font selector & size slider
            SectionHeader("TYPOGRAPHY")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TerminalFont.entries.forEach { font ->
                    val selected = font == settings.font
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFont(font) },
                        label = {
                            Text(
                                text = font.label,
                                fontFamily = if (font == TerminalFont.UBUNTU_MONO) UbuntuMonoFontFamily else JetBrainsMonoFontFamily,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent.copy(alpha = 0.2f),
                            selectedLabelColor = palette.accent,
                        ),
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Font size", fontSize = 14.sp, color = palette.foreground)
                    Text(
                        text = "${settings.fontSizeSp.roundToInt()} sp",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        color = palette.accent,
                    )
                }
                Slider(
                    value = settings.fontSizeSp,
                    onValueChange = onChangeFontSize,
                    valueRange = 10f..22f,
                    steps = 11,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                    ),
                )
            }

            HorizontalDivider(color = palette.borderSubtle)

            // Cursor style
            SectionHeader("CURSOR")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CursorStyle.entries.forEach { style ->
                    val selected = style == settings.cursorStyle
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCursorStyle(style) },
                        label = { Text(style.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent.copy(alpha = 0.2f),
                            selectedLabelColor = palette.accent,
                        ),
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            ToggleRow("Blinking cursor", settings.cursorBlink, onToggleCursorBlink)
            ToggleRow("Word wrap output", settings.wordWrap, onToggleWordWrap)
            ToggleRow("Show soft extra-keys bar", settings.showExtraKeys, onToggleExtraKeys)
            ToggleRow("Show non-zero exit code in prompt", settings.showExitCodeInPrompt, onToggleExitCode)
            ToggleRow("Haptic terminal bell", settings.hapticBell, onToggleHapticBell)

            HorizontalDivider(color = palette.borderSubtle)

            SectionHeader("SCROLLBACK BUFFER")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1000, 3000, 5000, 10000).forEach { limit ->
                    FilterChip(
                        selected = settings.scrollbackLimit == limit,
                        onClick = { onSelectScrollback(limit) },
                        label = { Text("${limit / 1000}k") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accent.copy(alpha = 0.2f),
                            selectedLabelColor = palette.accent,
                        ),
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onRestoreDotfiles,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("restore_dotfiles_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = null,
                    tint = palette.foreground,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Restore default .shrc & .profile", color = palette.foreground)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    val palette = LocalTerminalPalette.current
    Text(
        text = title,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = palette.foregroundMuted,
    )
}

@Composable
private fun PaletteSwatchCard(
    scheme: TerminalPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activePalette = LocalTerminalPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(scheme.background)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) activePalette.accent else activePalette.borderSubtle,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable { onClick() }
            .padding(10.dp)
            .testTag("palette_${scheme.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = scheme.displayName,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.foreground,
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = scheme.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "user@sh",
                fontFamily = UbuntuMonoFontFamily,
                fontSize = 11.sp,
                color = scheme.promptUser,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = ":~$",
                fontFamily = UbuntuMonoFontFamily,
                fontSize = 11.sp,
                color = scheme.promptPath,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "ls",
                fontFamily = UbuntuMonoFontFamily,
                fontSize = 11.sp,
                color = scheme.foreground,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(1, 2, 3, 4, 5, 6).forEach { idx ->
                Box(
                    modifier = Modifier
                        .size(width = 14.dp, height = 6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(scheme.ansi[idx + 8]),
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalTerminalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = palette.foreground,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.chromeBackground,
                checkedTrackColor = palette.accent,
            ),
        )
    }
}
