package com.example.vibetuner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vibetuner.ui.theme.VibeTunerTheme
import com.example.vibetuner.ui.tuner.TunerScreen
import com.example.vibetuner.ui.tuner.TunerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: TunerViewModel by lazy {
        val container = (application as VibeTunerApplication).container
        ViewModelProvider(
            this,
            TunerViewModel.factory(
                pitchSource = container.pitchSource,
                audioFocusController = container.audioFocusController,
                settingsRepository = container.settingsRepository,
                spectralProfiler = container.spectralProfiler,
                tuningEvaluator = container.tuningEvaluator
            )
        )[TunerViewModel::class.java]
    }

    private val microphonePermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onPermissionChanged(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VibeTunerTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(uiState.keepScreenOn) {
                    if (uiState.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                TunerScreen(
                    state = uiState,
                    onEvent = viewModel::onEvent,
                    onRequestMicrophonePermission = ::requestMicrophonePermission,
                    onOpenAppSettings = ::openAppSettings
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onHostStarted(hasMicrophonePermission())
    }

    override fun onStop() {
        viewModel.onHostStopped()
        super.onStop()
    }

    private fun requestMicrophonePermission() {
        microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
        )
    }

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
}
