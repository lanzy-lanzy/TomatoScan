package com.ml.tomatoscan.ui.screens

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import com.ml.tomatoscan.utils.ImageQualityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import android.widget.Toast
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.ml.tomatoscan.R
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.ml.tomatoscan.analysis.FittedPhoto
import com.ml.tomatoscan.analysis.LeafTarget
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ml.tomatoscan.ui.screens.analysis.ActionButtons
import com.ml.tomatoscan.ui.screens.analysis.AnalysisContent
import com.ml.tomatoscan.ui.screens.analysis.CameraPreview
import com.ml.tomatoscan.ui.screens.analysis.rememberScanSpeech
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import com.ml.tomatoscan.viewmodels.TomatoScanViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    viewModel: TomatoScanViewModel,
    onCameraVisibilityChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scanResult by viewModel.scanResult.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val imageUri by viewModel.analysisImageUri.collectAsState()
    val directCameraMode by viewModel.directCameraMode.collectAsState()
    val aiProviderStatus by viewModel.aiProviderStatus.collectAsState()
    var showCameraPreview by rememberSaveable { mutableStateOf(false) }
    var imageFromCamera by rememberSaveable { mutableStateOf(false) }
    val stage by viewModel.stage.collectAsState()
    BackHandler(enabled = showCameraPreview || imageUri != null || scanResult != null) {
        if (showCameraPreview) showCameraPreview = false else viewModel.clearAnalysisState()
    }

    LaunchedEffect(showCameraPreview) {
        onCameraVisibilityChanged(showCameraPreview)
    }

    DisposableEffect(Unit) {
        onDispose {
            onCameraVisibilityChanged(false)
        }
    }

    val speech = rememberScanSpeech(context, LocalConfiguration.current.locales[0])
    var spokenTimestamp by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(scanResult, showCameraPreview, speech.ready, isLoading) {
        val result = scanResult
        if (result == null || showCameraPreview || isLoading) {
            speech.stop()
        } else if (speech.ready && result.timestamp != spokenTimestamp) {
            spokenTimestamp = result.timestamp
            speech.speak(result)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            showCameraPreview = true
        } else {
            Log.e("AnalysisScreen", "Camera permission denied.")
            Toast.makeText(context, "Camera permission is required to take a photo.", Toast.LENGTH_SHORT).show()
        }
    }

    // Auto-trigger camera when in direct camera mode
    LaunchedEffect(directCameraMode) {
        if (directCameraMode) {
            when (PackageManager.PERMISSION_GRANTED) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) -> {
                    showCameraPreview = true
                    viewModel.setDirectCameraMode(false) // Reset the flag
                }
                else -> {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    viewModel.setDirectCameraMode(false) // Reset the flag
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            viewModel.setAnalysisImageUri(it)
            imageFromCamera = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (scanResult != null || showCameraPreview || imageUri != null) {
                    IconButton(onClick = {
                        when {
                            showCameraPreview -> showCameraPreview = false
                            else -> viewModel.clearAnalysisState()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = "Tomato Analysis",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "Report provider: ${aiProviderStatus.activeProvider.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.86f)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (showCameraPreview) {
                CameraPreview(
                    onImageCaptured = { uri ->
                        showCameraPreview = false
                        viewModel.setAnalysisImageUri(uri)
                        imageFromCamera = true
                    },
                    onError = { exc ->
                        Log.e("AnalysisScreen", "Image capture error: ${exc.message}", exc)
                        Toast.makeText(
                            context,
                            "Failed to capture photo: ${exc.message ?: "Please try again"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onClose = { showCameraPreview = false },
                    onOpenGallery = {
                        showCameraPreview = false
                        galleryLauncher.launch("image/*")
                    }
                )
            } else {
                val currentUri = imageUri
                when {
                    isLoading -> {
                        currentUri?.let { AnalysisInProgressScreen(uri = it, stage = stage) }
                    }
                    scanResult != null -> {
                        currentUri?.let {
                            AnalysisContent(
                                viewModel = viewModel,
                                imageUri = it,
                                onAnalyzeAnother = {
                                    viewModel.clearAnalysisState()
                                },
                                speechActions = {
                                    val result = scanResult
                                    if (speech.ready && result != null) {
                                        FilledTonalButton(onClick = {
                                            if (speech.speaking) speech.stop() else speech.speak(result)
                                        }) {
                                            Text(stringResource(if (speech.speaking) R.string.scan_voice_stop else R.string.scan_voice_listen))
                                        }
                                    } else if (speech.unavailable) {
                                        Text(stringResource(R.string.scan_voice_unavailable),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            )
                        }

                    }
                    currentUri != null -> {
                        ImagePreview(
                            uri = currentUri,
                            fromCamera = imageFromCamera,
                            onAnalyze = { bitmap, target -> viewModel.analyzeImage(bitmap, currentUri, target) },
                            onRetake = {
                                viewModel.setAnalysisImageUri(null)
                                if (imageFromCamera) {
                                    showCameraPreview = true
                                } else {
                                    galleryLauncher.launch("image/*")
                                }
                            }
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp)
                                .navigationBarsPadding()
                                .padding(bottom = 112.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CenterFocusStrong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = "Analyze Tomato Leaf",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Capture a clear photo or upload from your gallery for instant disease detection and treatment guidance.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(28.dp))
                            ActionButtons(
                                onCaptureClick = {
                                    when (PackageManager.PERMISSION_GRANTED) {
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) -> {
                                            showCameraPreview = true
                                        }
                                        else -> {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    }
                                },
                                onUploadClick = { galleryLauncher.launch("image/*") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagePreview(
    uri: Uri,
    fromCamera: Boolean,
    onAnalyze: (Bitmap, LeafTarget?) -> Unit,
    onRetake: () -> Unit
) {
    val context = LocalContext.current
    var selected by remember(uri) { mutableStateOf<LeafTarget?>(null) }
    var ready by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var hint by remember(uri) { mutableStateOf("Checking photo quality…") }
    val failure = stringResource(R.string.scan_photo_open_failed)
    LaunchedEffect(uri) {
        try {
            // Coil applies EXIF orientation to both camera and gallery images.
            val request = ImageRequest.Builder(context).data(uri)
                .size(1600).scale(Scale.FIT).precision(Precision.INEXACT)
                .memoryCachePolicy(CachePolicy.DISABLED).allowHardware(false).build()
            val response = context.imageLoader.execute(request)
            val bitmap = ((response as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            if (bitmap == null) {
                hint = failure
                return@LaunchedEffect
            }
            val quality = withContext(Dispatchers.Default) { ImageQualityValidator.validateImageQuality(bitmap) }
            if (quality.isValid) {
                ready = bitmap
                hint = "Tap a leaf to choose it, or use automatic detection"
            } else {
                hint = quality.issues.first() + ". " + quality.suggestions.first() + "."
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("AnalysisScreen", "Unable to prepare the selected photo", error)
            hint = failure
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val photo = ready
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(top = 80.dp, bottom = 184.dp)) {
            AsyncImage(
                model = photo ?: uri,
                contentDescription = "Leaf photo preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
            if (photo != null) {
                Canvas(Modifier.fillMaxSize().pointerInput(photo) {
                    detectTapGestures { tap ->
                        val frame = FittedPhoto(photo.width, photo.height, size.width, size.height)
                        frame.targetAt(tap.x, tap.y)?.let { selected = it }
                    }
                }) {
                    selected?.let { point ->
                        val frame = FittedPhoto(photo.width, photo.height, size.width.toInt(), size.height.toInt())
                        val center = Offset(frame.left + point.x * frame.width, frame.top + point.y * frame.height)
                        drawCircle(Color.Black, 19.dp.toPx(), center, style = Stroke(5.dp.toPx()))
                        drawCircle(Color.White, 19.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                        drawCircle(Color(0xFF89FFBC), 4.dp.toPx(), center)
                    }
                }
            }
        }

        // Top subtle status badge
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clickable(enabled = selected != null) { selected = null },
            shape = RoundedCornerShape(20.dp),
            color = Color.Black.copy(alpha = 0.58f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
        ) {
            Text(
                text = if (selected == null) hint else "Leaf selected  /  Tap here to reset",
                textAlign = TextAlign.Center,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Bottom frosted gradient action bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.88f)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 118.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onRetake,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
            ) {
                Icon(Icons.Default.Replay, contentDescription = "Retake", modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (fromCamera) "Retake" else "Change",
                    fontWeight = FontWeight.SemiBold
                )
            }
            Button(
                enabled = ready != null,
                onClick = { ready?.let { onAnalyze(it, selected) } },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1.25f)
                    .height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Default.Science, contentDescription = "Analyze", modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Analyze Leaf",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AnalysisInProgressScreen(uri: Uri, stage: String) {

    val infiniteTransition = rememberInfiniteTransition(label = "scanner")
    val scanPosition by infiniteTransition.animateFloat(
        initialValue = -0.1f, // Start off-screen
        targetValue = 1.1f, // End off-screen
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan_position"
    )
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = uri,
            contentDescription = "Analyzing Image",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasHeight = size.height
            val canvasWidth = size.width
            val lineY = canvasHeight * scanPosition

            // Dark overlay
            drawRect(color = Color.Black.copy(alpha = 0.6f))

            // Glowing scanner line
            val scannerBrush = Brush.verticalGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0f),
                    primaryColor.copy(alpha = 0.8f),
                    primaryColor,
                    primaryColor.copy(alpha = 0.8f),
                    primaryColor.copy(alpha = 0f)
                ),
                startY = lineY - 20.dp.toPx(),
                endY = lineY + 20.dp.toPx()
            )
            drawLine(
                brush = scannerBrush,
                start = Offset(0f, lineY),
                end = Offset(canvasWidth, lineY),
                strokeWidth = 40.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(64.dp),
                color = Color.White,
                strokeWidth = 4.dp
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                stage,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}