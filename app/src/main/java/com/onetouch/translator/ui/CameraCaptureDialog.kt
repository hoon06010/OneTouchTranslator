package com.onetouch.translator.ui

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonVariant
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsRadius
import java.io.File

/**
 * Full-screen CameraX capture overlay supporting:
 * - Single-shot capture (`allowMultiple = false`) for product labels & offline menu crops.
 * - Multi-page capture (`allowMultiple = true`) for online Gemini Vision menu parsing.
 */
@Composable
internal fun CameraCaptureOverlay(
    title: String,
    subtitle: String,
    allowMultiple: Boolean,
    onCapturedUris: (List<Uri>) -> Unit,
    onOpenGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val capturedUris = remember { mutableStateListOf<Uri>() }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(flashMode)
            .build()
    }

    DisposableEffect(flashMode) {
        imageCapture.flashMode = flashMode
        onDispose { }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            runCatching {
                val cameraProvider = providerFuture.get()
                boundProvider = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            }.onFailure { err ->
                cameraError = err.message ?: "카메라를 준비하지 못했어요."
            }
        }
        providerFuture.addListener(listener, mainExecutor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
        }
    }

    fun takePhoto() {
        if (isCapturing) return
        isCapturing = true
        cameraError = null

        val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
        capturesDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(12)
            ?.forEach { it.delete() }

        val outputFile = File(capturesDir, "cap_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    val uri = Uri.fromFile(outputFile)
                    if (allowMultiple) {
                        capturedUris.add(uri)
                    } else {
                        onCapturedUris(listOf(uri))
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    cameraError = exception.message ?: "사진을 찍지 못했어요. 다시 시도해 주세요."
                }
            }
        )
    }

    val flashLabel = when (flashMode) {
        ImageCapture.FLASH_MODE_ON -> "플래시 켜짐"
        ImageCapture.FLASH_MODE_OFF -> "플래시 꺼짐"
        else -> "플래시 자동"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.darkViewport)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = CloseVector,
                        contentDescription = "카메라 닫기",
                        tint = TdsColors.white
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        color = TdsColors.white,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        color = TdsColors.grey200,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(TdsRadius.pill))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(TdsRadius.pill))
                        .clickable {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                else -> ImageCapture.FLASH_MODE_AUTO
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = FlashVector,
                        contentDescription = flashLabel,
                        tint = if (flashMode == ImageCapture.FLASH_MODE_ON) TdsColors.yellow500 else TdsColors.white,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> "ON"
                            ImageCapture.FLASH_MODE_OFF -> "OFF"
                            else -> "AUTO"
                        },
                        color = if (flashMode == ImageCapture.FLASH_MODE_ON) TdsColors.yellow500 else TdsColors.white,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Center subtle framing guide
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 32.dp)
                    .border(
                        width = 1.5.dp,
                        color = Color.White.copy(alpha = 0.38f),
                        shape = RoundedCornerShape(TdsRadius.xl)
                    ),
                contentAlignment = Alignment.TopCenter
            ) {
                cameraError?.let { errorText ->
                    Box(
                        modifier = Modifier
                            .padding(16.dp)
                            .clip(RoundedCornerShape(TdsRadius.md))
                            .background(TdsColors.red600.copy(alpha = 0.9f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = errorText,
                            color = TdsColors.white,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Bottom shutter controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (allowMultiple && capturedUris.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TdsBadge(
                            text = "촬영됨 ${capturedUris.size}장",
                            tone = TdsBadgeTone.SUCCESS
                        )
                        TdsButton(
                            text = "완료 (${capturedUris.size}장 분석)",
                            onClick = { onCapturedUris(capturedUris.toList()) },
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.FILL_SUCCESS,
                            leadingIcon = CheckVector
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(TdsRadius.md))
                            .clickable(onClick = onOpenGallery)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = ImageGalleryVector,
                            contentDescription = "갤러리",
                            tint = TdsColors.white,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = "갤러리", color = TdsColors.white, fontSize = 11.sp)
                    }

                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(4.dp, TdsColors.white, CircleShape)
                            .clickable(enabled = !isCapturing, onClick = ::takePhoto)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(if (isCapturing) TdsColors.grey400 else TdsColors.white),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCapturing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                                color = TdsColors.blue500
                            )
                        }
                    }

                    if (allowMultiple && capturedUris.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(TdsRadius.md))
                                .clickable { capturedUris.removeAt(capturedUris.lastIndex) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = DeleteVector,
                                contentDescription = "마지막 사진 취소",
                                tint = TdsColors.yellow500,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "취소", color = TdsColors.yellow500, fontSize = 11.sp)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(56.dp))
                    }
                }
            }
        }
    }
}
