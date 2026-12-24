package com.onetouch.translator

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.onetouch.translator.ui.OneTouchTranslatorScreen
import com.onetouch.translator.ui.OneTouchTranslatorTheme
import com.onetouch.translator.ui.TranslatorViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: TranslatorViewModel by viewModels()

    private val permissionPrefs by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startNewRecording(forceRestart = true)
        } else {
            viewModel.onPermissionDenied()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        configureLockScreenAndWakeUp()
        super.onCreate(savedInstanceState)

        val darkBarStyle = SystemBarStyle.dark(Color.parseColor("#0B0F17"))
        enableEdgeToEdge(
            statusBarStyle = darkBarStyle,
            navigationBarStyle = darkBarStyle
        )

        setContent {
            OneTouchTranslatorTheme {
                OneTouchTranslatorScreen(
                    viewModel = viewModel,
                    onRequestPermission = ::handlePermissionRequestFromUi
                )
            }
        }

        if (savedInstanceState == null && viewModel.shouldAutoRecordOnLaunch()) {
            triggerZeroClickStart(forceRestart = true)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshExternalStatuses()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureLockScreenAndWakeUp()
        if (viewModel.shouldAutoRecordOnLaunch()) {
            triggerZeroClickStart(forceRestart = true)
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
        super.onStop()
    }

    private fun configureLockScreenAndWakeUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun triggerZeroClickStart(forceRestart: Boolean) {
        if (hasRecordAudioPermission()) {
            viewModel.startNewRecording(forceRestart = forceRestart)
        } else {
            launchAudioPermissionRequest()
        }
    }

    private fun handlePermissionRequestFromUi() {
        if (hasRecordAudioPermission()) {
            viewModel.startNewRecording(forceRestart = true)
            return
        }

        val askedBefore = permissionPrefs.getBoolean(KEY_ASKED_RECORD_AUDIO, false)
        val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.RECORD_AUDIO
        )

        if (askedBefore && !shouldShowRationale) {
            openAppSettings()
        } else {
            launchAudioPermissionRequest()
        }
    }

    private fun launchAudioPermissionRequest() {
        permissionPrefs.edit().putBoolean(KEY_ASKED_RECORD_AUDIO, true).apply()
        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun openAppSettings() {
        val settingsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(settingsIntent)
    }

    private companion object {
        const val PREFS_NAME = "translator_permissions"
        const val KEY_ASKED_RECORD_AUDIO = "asked_record_audio"
    }
}
