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
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.onetouch.translator.ui.CameraCaptureOverlay
import com.onetouch.translator.ui.CameraCaptureRequest
import com.onetouch.translator.ui.OneTouchTranslatorScreen
import com.onetouch.translator.ui.TranslatorViewModel
import com.onetouch.translator.ui.VisionViewModel
import com.onetouch.translator.ui.theme.OneTouchTranslatorTheme
import com.onetouch.translator.vision.MainHomeTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: TranslatorViewModel by viewModels()
    private val visionViewModel: VisionViewModel by viewModels()

    private val activeCameraRequest = MutableStateFlow<CameraCaptureRequest?>(null)
    private var pendingCameraRequest: CameraCaptureRequest? = null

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

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val pending = pendingCameraRequest
        pendingCameraRequest = null
        if (isGranted && pending != null) {
            activeCameraRequest.value = pending
        } else {
            Toast.makeText(
                this,
                "카메라 권한이 필요해요. 권한을 허용하거나 갤러리에서 사진을 골라 주세요.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val productGalleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            visionViewModel.selectTab(MainHomeTab.PRODUCT_TRANSLATE)
            visionViewModel.onProductImageSelected(uri)
        }
    }

    private val menuGalleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            visionViewModel.selectTab(MainHomeTab.MENU_CALCULATOR)
            visionViewModel.onMenuImagesSelected(
                uris = uris,
                isOnline = viewModel.isOnline.value,
                effectiveGeminiApiKey = viewModel.effectiveGeminiApiKey(),
                forceOfflineCrop = false
            )
        }
    }

    private val gemmaModelFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            visionViewModel.importGemmaModelFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        configureLockScreenAndWakeUp()
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                visionViewModel.toastEvents.collect { message ->
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
            }
        }

        val statusBarStyle = SystemBarStyle.light(
            Color.TRANSPARENT,
            Color.parseColor("#D1D6DB")
        )
        val navBarStyle = SystemBarStyle.light(
            Color.WHITE,
            Color.parseColor("#E5E8EB")
        )
        enableEdgeToEdge(
            statusBarStyle = statusBarStyle,
            navigationBarStyle = navBarStyle
        )

        setContent {
            OneTouchTranslatorTheme {
                val cameraReq by activeCameraRequest.collectAsStateWithLifecycle()

                OneTouchTranslatorScreen(
                    viewModel = viewModel,
                    visionViewModel = visionViewModel,
                    isCameraOverlayOpen = cameraReq != null,
                    onRequestPermission = ::handlePermissionRequestFromUi,
                    onRequestCameraCapture = ::handleCameraRequestFromUi,
                    onPickProductGallery = { productGalleryLauncher.launch("image/*") },
                    onPickMenuGallery = { menuGalleryLauncher.launch("image/*") },
                    onImportGemmaModelFile = { gemmaModelFilePicker.launch(arrayOf("*/*")) }
                )

                cameraReq?.let { req ->
                    val allowMulti = req == CameraCaptureRequest.MENU_HYBRID &&
                        viewModel.isOnline.value &&
                        viewModel.hasEffectiveGeminiApiKey()
                    val (title, subtitle) = when (req) {
                        CameraCaptureRequest.PRODUCT_SINGLE ->
                            "상품 촬영" to "베트남어 라벨이나 성분표가 선명하게 나오도록 찍어 주세요."
                        CameraCaptureRequest.MENU_HYBRID ->
                            if (allowMulti) {
                                "메뉴판 촬영 (여러 장 가능)" to "촬영 후 완료를 누르면 메뉴 전체를 한 번에 정리해요."
                            } else {
                                "메뉴판 촬영 (오프라인 크롭)" to "촬영 후 3~5개 메뉴 영역을 크롭해 누적 추가해요."
                            }
                        CameraCaptureRequest.MENU_OFFLINE_CROP ->
                            "메뉴 영역 촬영 (오프라인)" to "촬영 후 3~5개 항목을 크게 크롭해 Gemma 4로 추출해요."
                    }

                    CameraCaptureOverlay(
                        title = title,
                        subtitle = subtitle,
                        allowMultiple = allowMulti,
                        onCapturedUris = { uris ->
                            activeCameraRequest.value = null
                            if (uris.isEmpty()) return@CameraCaptureOverlay
                            when (req) {
                                CameraCaptureRequest.PRODUCT_SINGLE -> {
                                    visionViewModel.onProductImageSelected(uris.first())
                                }
                                CameraCaptureRequest.MENU_HYBRID -> {
                                    visionViewModel.onMenuImagesSelected(
                                        uris = uris,
                                        isOnline = viewModel.isOnline.value,
                                        effectiveGeminiApiKey = viewModel.effectiveGeminiApiKey(),
                                        forceOfflineCrop = false
                                    )
                                }
                                CameraCaptureRequest.MENU_OFFLINE_CROP -> {
                                    visionViewModel.onMenuImagesSelected(
                                        uris = uris,
                                        isOnline = viewModel.isOnline.value,
                                        effectiveGeminiApiKey = viewModel.effectiveGeminiApiKey(),
                                        forceOfflineCrop = true
                                    )
                                }
                            }
                        },
                        onOpenGallery = {
                            activeCameraRequest.value = null
                            if (req == CameraCaptureRequest.PRODUCT_SINGLE) {
                                productGalleryLauncher.launch("image/*")
                            } else {
                                menuGalleryLauncher.launch("image/*")
                            }
                        },
                        onDismiss = { activeCameraRequest.value = null }
                    )
                }
            }
        }

        if (savedInstanceState == null &&
            visionViewModel.activeTab.value == MainHomeTab.VOICE_TRANSLATOR &&
            viewModel.shouldAutoRecordOnLaunch()
        ) {
            triggerZeroClickStart(forceRestart = true)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshExternalStatuses()
        visionViewModel.refreshGemmaModelStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureLockScreenAndWakeUp()
        if (visionViewModel.activeTab.value == MainHomeTab.VOICE_TRANSLATOR &&
            viewModel.shouldAutoRecordOnLaunch()
        ) {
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

    private fun handleCameraRequestFromUi(request: CameraCaptureRequest) {
        viewModel.cancelListeningToIdle()
        if (hasCameraPermission()) {
            activeCameraRequest.value = request
            return
        }

        val askedBefore = permissionPrefs.getBoolean(KEY_ASKED_CAMERA, false)
        val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.CAMERA
        )

        if (askedBefore && !shouldShowRationale) {
            Toast.makeText(
                this,
                "앱 설정에서 카메라 권한을 허용해 주세요.",
                Toast.LENGTH_LONG
            ).show()
            openAppSettings()
        } else {
            pendingCameraRequest = request
            permissionPrefs.edit().putBoolean(KEY_ASKED_CAMERA, true).apply()
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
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

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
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
        const val KEY_ASKED_CAMERA = "asked_camera"
    }
}
