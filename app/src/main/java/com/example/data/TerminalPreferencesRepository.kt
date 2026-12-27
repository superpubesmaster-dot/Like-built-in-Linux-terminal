package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.terminal.CursorStyle
import com.example.terminal.TerminalFont
import com.example.terminal.TerminalSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.terminalDataStore: DataStore<Preferences> by preferencesDataStore(name = "terminal_prefs")

class TerminalPreferencesRepository(private val context: Context) {
    private object Keys {
        val PALETTE_ID = stringPreferencesKey("palette_id")
        val FONT_ID = stringPreferencesKey("font_id")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val CURSOR_STYLE = stringPreferencesKey("cursor_style")
        val CURSOR_BLINK = booleanPreferencesKey("cursor_blink")
        val WORD_WRAP = booleanPreferencesKey("word_wrap")
        val SHOW_EXTRA_KEYS = booleanPreferencesKey("show_extra_keys")
        val HAPTIC_BELL = booleanPreferencesKey("haptic_bell")
        val SCROLLBACK_LIMIT = intPreferencesKey("scrollback_limit")
        val SHOW_EXIT_CODE = booleanPreferencesKey("show_exit_code")
    }

    val settingsFlow: Flow<TerminalSettings> = context.terminalDataStore.data.map { prefs ->
        TerminalSettings(
            paletteId = prefs[Keys.PALETTE_ID] ?: "adwaita",
            font = TerminalFont.fromId(prefs[Keys.FONT_ID] ?: TerminalFont.UBUNTU_MONO.id),
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 13f).coerceIn(10f, 22f),
            cursorStyle = CursorStyle.fromId(prefs[Keys.CURSOR_STYLE] ?: CursorStyle.BLOCK.id),
            cursorBlink = prefs[Keys.CURSOR_BLINK] ?: true,
            wordWrap = prefs[Keys.WORD_WRAP] ?: true,
            showExtraKeys = prefs[Keys.SHOW_EXTRA_KEYS] ?: true,
            hapticBell = prefs[Keys.HAPTIC_BELL] ?: true,
            scrollbackLimit = prefs[Keys.SCROLLBACK_LIMIT] ?: 3000,
            showExitCodeInPrompt = prefs[Keys.SHOW_EXIT_CODE] ?: true,
        )
    }

    suspend fun update(transform: (TerminalSettings) -> TerminalSettings) {
        context.terminalDataStore.edit { prefs ->
            val current = TerminalSettings(
                paletteId = prefs[Keys.PALETTE_ID] ?: "adwaita",
                font = TerminalFont.fromId(prefs[Keys.FONT_ID] ?: TerminalFont.UBUNTU_MONO.id),
                fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 13f).coerceIn(10f, 22f),
                cursorStyle = CursorStyle.fromId(prefs[Keys.CURSOR_STYLE] ?: CursorStyle.BLOCK.id),
                cursorBlink = prefs[Keys.CURSOR_BLINK] ?: true,
                wordWrap = prefs[Keys.WORD_WRAP] ?: true,
                showExtraKeys = prefs[Keys.SHOW_EXTRA_KEYS] ?: true,
                hapticBell = prefs[Keys.HAPTIC_BELL] ?: true,
                scrollbackLimit = prefs[Keys.SCROLLBACK_LIMIT] ?: 3000,
                showExitCodeInPrompt = prefs[Keys.SHOW_EXIT_CODE] ?: true,
            )
            val next = transform(current)
            prefs[Keys.PALETTE_ID] = next.paletteId
            prefs[Keys.FONT_ID] = next.font.id
            prefs[Keys.FONT_SIZE_SP] = next.fontSizeSp.coerceIn(10f, 22f)
            prefs[Keys.CURSOR_STYLE] = next.cursorStyle.id
            prefs[Keys.CURSOR_BLINK] = next.cursorBlink
            prefs[Keys.WORD_WRAP] = next.wordWrap
            prefs[Keys.SHOW_EXTRA_KEYS] = next.showExtraKeys
            prefs[Keys.HAPTIC_BELL] = next.hapticBell
            prefs[Keys.SCROLLBACK_LIMIT] = next.scrollbackLimit
            prefs[Keys.SHOW_EXIT_CODE] = next.showExitCodeInPrompt
        }
    }
}
