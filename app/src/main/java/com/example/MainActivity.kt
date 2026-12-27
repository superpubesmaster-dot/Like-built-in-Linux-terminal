package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.TerminalScreen
import com.example.ui.TerminalViewModel
import com.example.ui.theme.TermShellTheme
import com.example.ui.theme.TerminalPalettes

class MainActivity : ComponentActivity() {
    private val viewModel: TerminalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val palette = TerminalPalettes.byId(settings.paletteId)
            val haptic = LocalHapticFeedback.current

            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/plain"),
            ) { uri ->
                if (uri != null) {
                    try {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(viewModel.getExportTranscript().toByteArray(Charsets.UTF_8))
                        }
                        viewModel.showToast("Transcript exported")
                    } catch (t: Throwable) {
                        viewModel.showToast("Export failed: ${t.message}")
                    }
                }
            }

            LaunchedEffect(settings.hapticBell) {
                viewModel.bellEvents.collect {
                    if (settings.hapticBell) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            }

            TermShellTheme(palette = palette) {
                TerminalScreen(
                    viewModel = viewModel,
                    onExportTranscript = {
                        exportLauncher.launch("termshell_transcript.txt")
                    },
                )
            }
        }
    }
}
