package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.AnswerEmerald
import com.example.ui.theme.AnswerEmeraldLight
import com.example.ui.theme.FormulaAmberLight
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SecondaryCyan
import com.example.util.ImagePreprocessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val TAG = "CameraScanScreen"

private enum class FocusState {
    IDLE,
    FOCUSING,
    LOCKED,
    FALLBACK
}

@Composable
fun CameraScanScreen(
    onImageCaptured: (Bitmap) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var isCapturing by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(false) }
    var isExposureBoostOn by remember { mutableStateOf(false) }
    var showGuideGrid by remember { mutableStateOf(true) }
    var cameraSelector by remember { mutableStateOf(CameraSelector.DEFAULT_BACK_CAMERA) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var showEmulatorTip by remember { mutableStateOf(true) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Camera zoom state (1f to maxZoomRatio)
    var currentZoomRatio by remember { mutableFloatStateOf(1.0f) }
    var maxZoomRatio by remember { mutableFloatStateOf(4.0f) }

    // Captured image review & clarity filter state
    var pendingOriginalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingEnhancedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var applyTextClarityBoost by remember { mutableStateOf(true) }

    // Tap-to-focus visual state
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusState by remember { mutableStateOf(FocusState.IDLE) }
    var focusTriggerId by remember { mutableIntStateOf(0) }

    val focusScale = remember { Animatable(1.45f) }
    val focusAlpha = remember { Animatable(0f) }

    BackHandler {
        if (pendingOriginalBitmap != null) {
            pendingOriginalBitmap = null
            pendingEnhancedBitmap = null
        } else {
            onClose()
        }
    }

    // Rebind CameraX whenever previewViewRef or cameraSelector changes
    LaunchedEffect(previewViewRef, cameraSelector) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = pv.surfaceProvider
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()
            imageCapture = capture

            try {
                cameraProvider.unbindAll()
                val viewPort = pv.viewPort
                val boundCamera = if (viewPort != null) {
                    val useCaseGroup = UseCaseGroup.Builder()
                        .addUseCase(preview)
                        .addUseCase(capture)
                        .setViewPort(viewPort)
                        .build()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        useCaseGroup
                    )
                } else {
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        capture
                    )
                }
                camera = boundCamera
                isTorchOn = false
                isExposureBoostOn = false
                currentZoomRatio = 1.0f
                maxZoomRatio = boundCamera.cameraInfo.zoomState.value?.maxZoomRatio?.coerceAtMost(5.0f) ?: 4.0f

                // Trigger continuous center focus on initial bind for sharp first frame
                pv.post {
                    try {
                        val centerPoint = pv.meteringPointFactory.createPoint(pv.width / 2f, pv.height * 0.44f)
                        val initAction = FocusMeteringAction.Builder(
                            centerPoint,
                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                        )
                            .setAutoCancelDuration(4, TimeUnit.SECONDS)
                            .build()
                        boundCamera.cameraControl.startFocusAndMetering(initAction)
                    } catch (_: Exception) {
                    }
                }
            } catch (exc: Exception) {
                Log.e(TAG, "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Animate & auto-dismiss the tap-to-focus indicator
    LaunchedEffect(focusTriggerId) {
        if (focusTriggerId > 0 && focusTapOffset != null) {
            focusAlpha.snapTo(1f)
            focusScale.snapTo(1.45f)
            focusScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            delay(1500L)
            focusAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 350)
            )
            focusTapOffset = null
            focusState = FocusState.IDLE
        }
    }

    // Photo picker fallback right from camera screen with proper EXIF orientation
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    ImagePreprocessor.decodeUriWithOrientation(context, uri)
                }
                if (decoded != null) {
                    val enhanced = withContext(Dispatchers.Default) {
                        ImagePreprocessor.enhanceForOcr(decoded)
                    }
                    pendingOriginalBitmap = decoded
                    pendingEnhancedBitmap = enhanced
                    applyTextClarityBoost = true
                }
            }
        }
    }

    // Animated scan line
    val infiniteTransition = rememberInfiniteTransition(label = "scan_line")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_progress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("camera_viewfinder_container")
    ) {
        // Camera PreviewView (COMPATIBLE mode keeps Compose overlay compositing crisp across devices/emulators)
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }.also { pv ->
                    previewViewRef = pv
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Viewfinder Target Box + Tap-to-Focus + Pinch-to-Zoom Overlay
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .pointerInput(camera, previewViewRef, maxZoomRatio) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            val nextZoom = (currentZoomRatio * zoom).coerceIn(1.0f, maxZoomRatio)
                            currentZoomRatio = nextZoom
                            camera?.cameraControl?.setZoomRatio(nextZoom)
                        }
                    }
                }
                .pointerInput(camera, previewViewRef) {
                    detectTapGestures { offset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focusTapOffset = offset
                        focusState = FocusState.FOCUSING
                        focusTriggerId++

                        val pv = previewViewRef
                        val cam = camera
                        if (pv != null && cam != null) {
                            try {
                                val factory = pv.meteringPointFactory
                                val meteringPoint = factory.createPoint(offset.x, offset.y)
                                val action = FocusMeteringAction.Builder(
                                    meteringPoint,
                                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                )
                                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                    .build()

                                val future = cam.cameraControl.startFocusAndMetering(action)
                                future.addListener({
                                    try {
                                        val result = future.get()
                                        focusState = if (result.isFocusSuccessful) {
                                            FocusState.LOCKED
                                        } else {
                                            FocusState.FALLBACK
                                        }
                                    } catch (_: Exception) {
                                        focusState = FocusState.FALLBACK
                                    }
                                }, ContextCompat.getMainExecutor(context))
                            } catch (e: Exception) {
                                Log.w(TAG, "Tap-to-focus not supported on this camera", e)
                                focusState = FocusState.FALLBACK
                            }
                        } else {
                            focusState = FocusState.FALLBACK
                        }
                    }
                }
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            val frameWidth = canvasWidth * 0.88f
            val frameHeight = canvasHeight * 0.48f
            val frameLeft = (canvasWidth - frameWidth) / 2f
            val frameTop = (canvasHeight - frameHeight) / 2f - 34.dp.toPx()

            // Dim darkened outside area
            drawRect(
                color = Color.Black.copy(alpha = 0.56f),
                size = size
            )

            // Transparent cut-out viewfinder (requires Offscreen compositing strategy)
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(frameLeft, frameTop),
                size = Size(frameWidth, frameHeight),
                cornerRadius = CornerRadius(20.dp.toPx()),
                blendMode = BlendMode.Clear
            )

            // Subtle Viewfinder Border
            drawRoundRect(
                color = Color.White.copy(alpha = 0.35f),
                topLeft = Offset(frameLeft, frameTop),
                size = Size(frameWidth, frameHeight),
                cornerRadius = CornerRadius(20.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Crisp Cyan Corner Alignment Brackets
            val bracketLen = 26.dp.toPx()
            val bracketStroke = 3.5.dp.toPx()
            val frameRight = frameLeft + frameWidth
            val frameBottom = frameTop + frameHeight

            // Top-Left
            drawLine(SecondaryCyan, Offset(frameLeft, frameTop + bracketLen), Offset(frameLeft, frameTop), bracketStroke)
            drawLine(SecondaryCyan, Offset(frameLeft, frameTop), Offset(frameLeft + bracketLen, frameTop), bracketStroke)
            // Top-Right
            drawLine(SecondaryCyan, Offset(frameRight - bracketLen, frameTop), Offset(frameRight, frameTop), bracketStroke)
            drawLine(SecondaryCyan, Offset(frameRight, frameTop), Offset(frameRight, frameTop + bracketLen), bracketStroke)
            // Bottom-Left
            drawLine(SecondaryCyan, Offset(frameLeft, frameBottom - bracketLen), Offset(frameLeft, frameBottom), bracketStroke)
            drawLine(SecondaryCyan, Offset(frameLeft, frameBottom), Offset(frameLeft + bracketLen, frameBottom), bracketStroke)
            // Bottom-Right
            drawLine(SecondaryCyan, Offset(frameRight - bracketLen, frameBottom), Offset(frameRight, frameBottom), bracketStroke)
            drawLine(SecondaryCyan, Offset(frameRight, frameBottom - bracketLen), Offset(frameRight, frameBottom), bracketStroke)

            // Optional Alignment Grid inside Viewfinder for level math/chemistry equations
            if (showGuideGrid) {
                val gridColor = Color.White.copy(alpha = 0.16f)
                val col1 = frameLeft + frameWidth / 3f
                val col2 = frameLeft + frameWidth * 2f / 3f
                val row1 = frameTop + frameHeight / 3f
                val row2 = frameTop + frameHeight * 2f / 3f
                drawLine(gridColor, Offset(col1, frameTop), Offset(col1, frameBottom), 1.dp.toPx())
                drawLine(gridColor, Offset(col2, frameTop), Offset(col2, frameBottom), 1.dp.toPx())
                drawLine(gridColor, Offset(frameLeft, row1), Offset(frameRight, row1), 1.dp.toPx())
                drawLine(gridColor, Offset(frameLeft, row2), Offset(frameRight, row2), 1.dp.toPx())
            }

            // Scanning laser line
            val lineY = frameTop + (frameHeight * scanProgress)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        SecondaryCyan,
                        Color.White,
                        SecondaryCyan,
                        Color.Transparent
                    )
                ),
                start = Offset(frameLeft + 10.dp.toPx(), lineY),
                end = Offset(frameLeft + frameWidth - 10.dp.toPx(), lineY),
                strokeWidth = 3.dp.toPx()
            )

            // Tap-to-Focus Visual Reticle Indicator
            val tapCenter = focusTapOffset
            val alpha = focusAlpha.value
            if (tapCenter != null && alpha > 0.01f) {
                val baseColor = when (focusState) {
                    FocusState.LOCKED -> AnswerEmeraldLight
                    FocusState.FOCUSING -> FormulaAmberLight
                    else -> Color.White
                }.copy(alpha = alpha)

                val reticleRadius = 32.dp.toPx() * focusScale.value
                val innerRadius = 5.dp.toPx()

                drawCircle(
                    color = baseColor.copy(alpha = alpha * 0.16f),
                    radius = reticleRadius + 6.dp.toPx(),
                    center = tapCenter
                )
                drawCircle(
                    color = baseColor,
                    radius = reticleRadius,
                    center = tapCenter,
                    style = Stroke(width = 2.4.dp.toPx())
                )

                val tickLength = 8.dp.toPx()
                drawLine(baseColor, Offset(tapCenter.x, tapCenter.y - reticleRadius), Offset(tapCenter.x, tapCenter.y - reticleRadius + tickLength), 2.2.dp.toPx())
                drawLine(baseColor, Offset(tapCenter.x, tapCenter.y + reticleRadius), Offset(tapCenter.x, tapCenter.y + reticleRadius - tickLength), 2.2.dp.toPx())
                drawLine(baseColor, Offset(tapCenter.x - reticleRadius, tapCenter.y), Offset(tapCenter.x - reticleRadius + tickLength, tapCenter.y), 2.2.dp.toPx())
                drawLine(baseColor, Offset(tapCenter.x + reticleRadius, tapCenter.y), Offset(tapCenter.x + reticleRadius - tickLength, tapCenter.y), 2.2.dp.toPx())
                drawCircle(color = baseColor, radius = innerRadius, center = tapCenter)
            }
        }

        // Top Control Bar (Close, Focus Status, Exposure, Grid, Torch, Switch)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 12.dp, start = 14.dp, end = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .size(48.dp)
                    .testTag("camera_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "بستن دوربین",
                    tint = Color.White
                )
            }

            // Focus status badge pill when tap-to-focus is active
            if (focusTapOffset != null && focusState != FocusState.IDLE) {
                val badgeColor = when (focusState) {
                    FocusState.LOCKED -> AnswerEmerald
                    FocusState.FOCUSING -> Color(0xFFD97706)
                    else -> Color(0xFF334155)
                }
                val badgeText = when (focusState) {
                    FocusState.LOCKED -> "فوکوس تثبیت شد ✓"
                    FocusState.FOCUSING -> "در حال تنظیم فوکوس..."
                    else -> "نوردهی تنظیم شد"
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = badgeColor.copy(alpha = 0.92f),
                    modifier = Modifier.testTag("camera_focus_status_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Exposure brightness boost toggle
                IconButton(
                    onClick = {
                        val cam = camera
                        if (cam != null) {
                            val expState = cam.cameraInfo.exposureState
                            if (expState.isExposureCompensationSupported) {
                                val nextBoost = !isExposureBoostOn
                                val targetIdx = if (nextBoost) {
                                    (expState.exposureCompensationRange.upper / 2).coerceAtLeast(1)
                                } else {
                                    0
                                }
                                cam.cameraControl.setExposureCompensationIndex(
                                    targetIdx.coerceIn(
                                        expState.exposureCompensationRange.lower,
                                        expState.exposureCompensationRange.upper
                                    )
                                )
                                isExposureBoostOn = nextBoost
                            }
                        }
                    },
                    modifier = Modifier
                        .background(
                            if (isExposureBoostOn) PrimaryBlue.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.55f),
                            CircleShape
                        )
                        .size(48.dp)
                        .testTag("camera_exposure_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Exposure,
                        contentDescription = "تنظیم روشنایی کاغذ",
                        tint = if (isExposureBoostOn) Color(0xFFFDE047) else Color.White
                    )
                }

                // Alignment grid toggle
                IconButton(
                    onClick = { showGuideGrid = !showGuideGrid },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .size(48.dp)
                        .testTag("camera_grid_button")
                ) {
                    Icon(
                        imageVector = if (showGuideGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                        contentDescription = "خطوط تراز",
                        tint = if (showGuideGrid) SecondaryCyan else Color.White
                    )
                }

                // Torch / Flash button
                IconButton(
                    onClick = {
                        val newTorch = !isTorchOn
                        camera?.cameraControl?.enableTorch(newTorch)
                        isTorchOn = newTorch
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .size(48.dp)
                        .testTag("camera_torch_button")
                ) {
                    Icon(
                        imageVector = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "فلاش",
                        tint = if (isTorchOn) Color(0xFFFDE047) else Color.White
                    )
                }

                // Switch Camera button
                IconButton(
                    onClick = {
                        cameraSelector = if (cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .size(48.dp)
                        .testTag("camera_switch_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "تغییر دوربین",
                        tint = Color.White
                    )
                }
            }
        }

        // Notice explaining real camera vs emulator
        if (showEmulatorTip && pendingOriginalBitmap == null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1E293B).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, SecondaryCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp, start = 24.dp, end = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = null,
                        tint = SecondaryCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "مسئله را داخل کادر آبی قرار دهید؛ کادر به‌صورت خودکار برش می‌خورد تا تشخیص دقیق‌تر شود.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showEmulatorTip = false },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن پیام",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Bottom Capture Controls + Zoom Preset Pills
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 22.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Zoom Preset Pills (1x, 1.5x, 2x)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1.0f to "1×", 1.5f to "1.5×", 2.0f to "2×").forEach { (ratio, label) ->
                    if (ratio <= maxZoomRatio + 0.05f) {
                        val isSelected = kotlin.math.abs(currentZoomRatio - ratio) < 0.2f
                        Surface(
                            onClick = {
                                val target = ratio.coerceIn(1.0f, maxZoomRatio)
                                currentZoomRatio = target
                                camera?.cameraControl?.setZoomRatio(target)
                            },
                            shape = CircleShape,
                            color = if (isSelected) SecondaryCyan else Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color.White else Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.testTag("camera_zoom_$label")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.Black else Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = SecondaryCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "برای فوکوس روی متن لمس کنید • زوم با دو انگشت",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Shortcut Button
                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.2f), CircleShape)
                        .size(48.dp)
                        .testTag("camera_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = "گالری",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Main Big Shutter Button
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (isCapturing) Color.Gray else Color.White)
                        .clickable(enabled = !isCapturing && imageCapture != null) {
                            val capture = imageCapture ?: return@clickable
                            isCapturing = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                            val executor = ContextCompat.getMainExecutor(context)
                            capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(imageProxy: ImageProxy) {
                                    val rawBitmap = imageProxyToBitmap(imageProxy)
                                    imageProxy.close()

                                    if (rawBitmap == null) {
                                        isCapturing = false
                                        return
                                    }

                                    coroutineScope.launch {
                                        val cropped = withContext(Dispatchers.Default) {
                                            if (canvasSize.width > 0 && canvasSize.height > 0) {
                                                val cw = canvasSize.width.toFloat()
                                                val ch = canvasSize.height.toFloat()
                                                val fw = cw * 0.88f
                                                val fh = ch * 0.48f
                                                val fl = (cw - fw) / 2f
                                                val topShiftPx = with(density) { 34.dp.toPx() }
                                                val ft = (ch - fh) / 2f - topShiftPx
                                                ImagePreprocessor.cropToViewfinder(
                                                    bitmap = rawBitmap,
                                                    viewWidth = cw,
                                                    viewHeight = ch,
                                                    frameLeft = fl,
                                                    frameTop = ft,
                                                    frameWidth = fw,
                                                    frameHeight = fh
                                                )
                                            } else {
                                                rawBitmap
                                            }
                                        }
                                        val enhanced = withContext(Dispatchers.Default) {
                                            ImagePreprocessor.enhanceForOcr(cropped)
                                        }
                                        pendingOriginalBitmap = cropped
                                        pendingEnhancedBitmap = enhanced
                                        applyTextClarityBoost = true
                                        isCapturing = false
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    Log.e(TAG, "Photo capture failed: ${exception.message}", exception)
                                    isCapturing = false
                                }
                            })
                        }
                        .testTag("shutter_capture_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            color = PrimaryBlue,
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 3.dp
                        )
                    }
                }

                // Spacer to balance gallery button
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        // Captured Photo Review & OCR Clarity Overlay
        AnimatedVisibility(
            visible = pendingOriginalBitmap != null,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(150))
        ) {
            val previewBmp = if (applyTextClarityBoost) {
                pendingEnhancedBitmap ?: pendingOriginalBitmap
            } else {
                pendingOriginalBitmap
            }

            if (previewBmp != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    color = Color(0xFF090D16)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "پیش‌نمایش و بهینه‌سازی تصویر",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "محدوده مسئله برش خورد؛ کیفیت متن را بررسی کنید",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            FilterChip(
                                selected = applyTextClarityBoost,
                                onClick = { applyTextClarityBoost = !applyTextClarityBoost },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (applyTextClarityBoost) "وضوح متن: روشن" else "وضوح متن: اصلی",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SecondaryCyan,
                                    selectedLabelColor = Color.Black,
                                    selectedLeadingIconColor = Color.Black,
                                    containerColor = Color(0xFF1E293B),
                                    labelColor = Color.White,
                                    iconColor = Color.White
                                ),
                                modifier = Modifier.testTag("camera_clarity_toggle_chip")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF111827))
                                .border(1.5.dp, SecondaryCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBmp.asImageBitmap(),
                                contentDescription = "پیش‌نمایش تصویر برش‌خورده",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pendingOriginalBitmap = null
                                    pendingEnhancedBitmap = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("camera_retake_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0xFF475569))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("گرفتن مجدد", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val chosen = previewBmp
                                    pendingOriginalBitmap = null
                                    pendingEnhancedBitmap = null
                                    onImageCaptured(chosen)
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(52.dp)
                                    .testTag("camera_confirm_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AnswerEmerald)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تایید و تشخیص", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    return try {
        val planeProxy = image.planes[0]
        val buffer = planeProxy.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

        // Rotate bitmap according to sensor orientation
        val rotationDegrees = image.imageInfo.rotationDegrees
        if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to decode ImageProxy to Bitmap", e)
        null
    }
}
