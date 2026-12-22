package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.RecordingService
import com.example.data.ThemeOption
import com.example.ui.VoxProApp
import com.example.ui.theme.VoxProTheme
import com.example.ui.viewmodel.VoxProViewModel

class MainActivity : ComponentActivity() {
    private var openRecorderRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openRecorderRequested = intent?.getBooleanExtra(RecordingService.EXTRA_OPEN_RECORDER, false) == true

        setContent {
            val viewModel: VoxProViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeOption) {
                ThemeOption.DARK -> true
                ThemeOption.LIGHT -> false
                ThemeOption.SYSTEM -> isSystemInDarkTheme()
            }

            VoxProTheme(darkTheme = darkTheme) {
                VoxProApp(
                    viewModel = viewModel,
                    openRecorderRequested = openRecorderRequested,
                    onConsumeOpenRecorder = { openRecorderRequested = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(RecordingService.EXTRA_OPEN_RECORDER, false)) {
            openRecorderRequested = true
        }
    }
}
