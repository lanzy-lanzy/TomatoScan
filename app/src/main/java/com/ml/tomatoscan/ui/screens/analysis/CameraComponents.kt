package com.ml.tomatoscan.ui.screens.analysis

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.MotionEvent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ml.tomatoscan.ui.theme.CrimsonDeep
import com.ml.tomatoscan.ui.theme.CrimsonPrimary
import com.ml.tomatoscan.ui.theme.CrimsonPrimaryLight
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    scaleType: PreviewView.ScaleType = PreviewView.ScaleType.FILL_CENTER,
    cameraSelector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA,
    onImageCaptured: (Uri) -> Unit,
    onError: (ImageCaptureException) -> Unit,
    onClose: () -> Unit,
    onOpenGallery: (() -> Unit)? = null
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var showGuide by remember { mutableStateOf(false) }
    var isCameraReady by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var isTorchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }

    // Auto-hide tap-to-focus indicator after a short moment
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900)
            focusTapOffset = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            try {
                boundCamera?.cameraControl?.enableTorch(false)
                boundCameraProvider?.unbindAll()
            } catch (e: Exception) {
                Log.e("CameraPreview", "Failed to unbind camera", e)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    this.scaleType = scaleType
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        boundCameraProvider = cameraProvider
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val resolvedSelector = when {
                            cameraProvider.hasCamera(cameraSelector) -> cameraSelector
                            cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                            cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                            else -> cameraSelector
                        }
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            resolvedSelector,
                            preview,
                            imageCapture
                        )
                        boundCamera = camera
                        hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                        isCameraReady = true
                    } catch (e: Exception) {
                        Log.e("CameraPreview", "Use case binding failed", e)
                        onError(
                            ImageCaptureException(
                                ImageCapture.ERROR_CAMERA_CLOSED,
                                "Unable to start camera: ${e.message}",
                                e
                            )
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))

                // Tap-to-focus on PreviewView
                previewView.setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val factory = previewView.meteringPointFactory
                        val point = factory.createPoint(event.x, event.y)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        boundCamera?.cameraControl?.startFocusAndMetering(action)
                        focusTapOffset = Offset(event.x, event.y)
                        view.performClick()
                    }
                    true
                }
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        ViewfinderOverlay(modifier = Modifier.fillMaxSize())

        // Tap-to-focus ring indicator
        AnimatedVisibility(
            visible = focusTapOffset != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(350))
        ) {
            focusTapOffset?.let { pos ->
                val ringPx = with(density) { 64.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pos.x - ringPx / 2f).roundToInt(),
                                (pos.y - ringPx / 2f).roundToInt()
                            )
                        }
                        .size(64.dp)
                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                        .padding(6.dp)
                        .border(1.dp, CrimsonPrimaryLight.copy(alpha = 0.85f), CircleShape)
                )
            }
        }

        // Top controls: Close, Torch/Flash toggle, and Help Guide
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CameraControlCircleButton(
                icon = Icons.Default.Close,
                contentDescription = "Close Camera",
                onClick = onClose
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasFlashUnit) {
                    CameraControlCircleButton(
                        icon = if (isTorchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = if (isTorchEnabled) "Turn Flash Off" else "Turn Flash On",
                        highlighted = isTorchEnabled,
                        onClick = {
                            val next = !isTorchEnabled
                            isTorchEnabled = next
                            boundCamera?.cameraControl?.enableTorch(next)
                        }
                    )
                }
                CameraControlCircleButton(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Show Guide",
                    onClick = { showGuide = true }
                )
            }
        }

        // Bottom controls: Frosted instruction pill + Gallery shortcut + Shutter Capture Button
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f),
                            Color.Black.copy(alpha = 0.82f)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
            ) {
                Text(
                    text = if (isCapturing) "Capturing leaf photo..." else "Center a single leaf • Tap screen to focus",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left slot: Gallery shortcut
                if (onOpenGallery != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable(onClick = onOpenGallery)
                    ) {
                        Surface(
                            modifier = Modifier.size(50.dp),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "Open Gallery",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Gallery",
                            color = Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(50.dp))
                }

                // Center slot: Dual-ring tactile Capture Shutter Button
                CaptureButton(
                    enabled = isCameraReady && !isCapturing,
                    isCapturing = isCapturing,
                    onClick = {
                        if (!isCameraReady || isCapturing) return@CaptureButton
                        isCapturing = true
                        takePhoto(
                            context = context,
                            imageCapture = imageCapture,
                            onImageCaptured = { uri ->
                                isCapturing = false
                                onImageCaptured(uri)
                            },
                            onError = { exc ->
                                isCapturing = false
                                onError(exc)
                            }
                        )
                    }
                )

                // Right slot: Tips quick toggle to keep shutter visually centered
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { showGuide = true }
                ) {
                    Surface(
                        modifier = Modifier.size(50.dp),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.WbSunny,
                                contentDescription = "Lighting Tips",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tips",
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (showGuide) {
            CameraGuideOverlay(onDismiss = { showGuide = false })
        }
    }
}

@Composable
private fun CameraControlCircleButton(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(44.dp)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (highlighted) CrimsonPrimary else Color.Black.copy(alpha = 0.50f),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.25f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun CaptureButton(
    enabled: Boolean = true,
    isCapturing: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed && enabled) 0.90f else 1f, label = "shutter_scale")

    // Outer frosted shutter ring
    Box(
        modifier = Modifier
            .size(84.dp)
            .scale(scale)
            .alpha(if (enabled || isCapturing) 1f else 0.55f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.20f))
            .border(3.dp, Color.White, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Inner crimson gradient shutter core
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(CrimsonPrimaryLight, CrimsonPrimary, CrimsonDeep)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isCapturing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = Color.White,
                    strokeWidth = 3.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = "Take Photo",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
fun ViewfinderOverlay(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanner_transition")
    val scannerPosition by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanner_position"
    )
    val primaryColor = CrimsonPrimaryLight

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val frameSize = size.width * 0.78f
        val frameTop = (size.height - frameSize) * 0.42f
        val frameRect = Rect(
            left = (size.width - frameSize) / 2f,
            top = frameTop,
            right = (size.width + frameSize) / 2f,
            bottom = frameTop + frameSize
        )
        val cornerRadius = CornerRadius(24.dp.toPx())
        val cornerLength = 34.dp.toPx()

        // Dim area outside the viewfinder cutout
        drawRect(color = Color.Black.copy(alpha = 0.48f))

        // Punch out clear rounded viewfinder window
        drawRoundRect(
            topLeft = frameRect.topLeft,
            size = frameRect.size,
            cornerRadius = cornerRadius,
            color = Color.Transparent,
            blendMode = BlendMode.Clear
        )

        // Subtle inner frame border
        drawRoundRect(
            topLeft = frameRect.topLeft,
            size = frameRect.size,
            cornerRadius = cornerRadius,
            color = Color.White.copy(alpha = 0.25f),
            style = Stroke(width = 1.dp.toPx())
        )

        // Corner brackets
        val strokeWidth = 4.dp.toPx()

        // Top-left
        drawPath(
            path = Path().apply {
                moveTo(frameRect.left, frameRect.top + cornerLength)
                lineTo(frameRect.left, frameRect.top)
                lineTo(frameRect.left + cornerLength, frameRect.top)
            },
            color = primaryColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        // Top-right
        drawPath(
            path = Path().apply {
                moveTo(frameRect.right - cornerLength, frameRect.top)
                lineTo(frameRect.right, frameRect.top)
                lineTo(frameRect.right, frameRect.top + cornerLength)
            },
            color = primaryColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        // Bottom-left
        drawPath(
            path = Path().apply {
                moveTo(frameRect.left, frameRect.bottom - cornerLength)
                lineTo(frameRect.left, frameRect.bottom)
                lineTo(frameRect.left + cornerLength, frameRect.bottom)
            },
            color = primaryColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        // Bottom-right
        drawPath(
            path = Path().apply {
                moveTo(frameRect.right - cornerLength, frameRect.bottom)
                lineTo(frameRect.right, frameRect.bottom)
                lineTo(frameRect.right, frameRect.bottom - cornerLength)
            },
            color = primaryColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Glowing animated scan line
        val scannerY = frameRect.top + (frameRect.height * scannerPosition)
        val scannerBrush = Brush.horizontalGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0f),
                primaryColor.copy(alpha = 0.85f),
                Color.White.copy(alpha = 0.9f),
                primaryColor.copy(alpha = 0.85f),
                primaryColor.copy(alpha = 0f)
            )
        )
        drawLine(
            brush = scannerBrush,
            start = Offset(frameRect.left + 12.dp.toPx(), scannerY),
            end = Offset(frameRect.right - 12.dp.toPx(), scannerY),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun CameraGuideOverlay(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Camera Guide",
                        modifier = Modifier.size(30.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Tips for Accurate Detection",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                GuideTipRow("1", "Center a single tomato leaf inside the frame.")
                Spacer(modifier = Modifier.height(10.dp))
                GuideTipRow("2", "Use bright, even daylight (or toggle the flash in shade).")
                Spacer(modifier = Modifier.height(10.dp))
                GuideTipRow("3", "Tap the leaf on screen to lock sharp focus before capturing.")

                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Got it", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GuideTipRow(step: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    onImageCaptured: (Uri) -> Unit,
    onError: (ImageCaptureException) -> Unit
) {
    val outputDir = context.cacheDir.apply { mkdirs() }
    val photoFile = File(
        outputDir,
        "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(System.currentTimeMillis())}.jpg"
    )

    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val savedUri = try {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.provider",
                        photoFile
                    )
                } catch (e: Exception) {
                    Log.w("Camera", "FileProvider URI failed, falling back to file URI", e)
                    output.savedUri ?: Uri.fromFile(photoFile)
                }
                onImageCaptured(savedUri)
            }

            override fun onError(exc: ImageCaptureException) {
                Log.e("Camera", "Photo capture failed: ${exc.message}", exc)
                onError(exc)
            }
        }
    )
}
