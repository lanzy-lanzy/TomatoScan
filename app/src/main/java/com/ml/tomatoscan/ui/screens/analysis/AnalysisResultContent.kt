package com.ml.tomatoscan.ui.screens.analysis

import android.net.Uri
import coil.compose.AsyncImage
import java.text.NumberFormat
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ml.tomatoscan.data.DiseaseKnowledgeBase
import com.ml.tomatoscan.models.ScanResult
import com.ml.tomatoscan.ui.components.DiagnosticReportCard
import com.ml.tomatoscan.viewmodels.TomatoScanViewModel

@Composable
fun AnalysisContent(
    modifier: Modifier = Modifier,
    viewModel: TomatoScanViewModel,
    imageUri: Uri,
    onAnalyzeAnother: () -> Unit,
    speechActions: @Composable () -> Unit = {}
) {
    val scanResult by viewModel.scanResult.collectAsState()
    val report = scanResult?.diagnosticReport
    val diseaseName = scanResult?.diseaseDetected?.takeIf { it.isNotBlank() } ?: "No result yet"
    val uncertain = report?.isUncertain == true || scanResult?.quality == "Uncertain"
    val guidance = remember(diseaseName, report, uncertain) {
        if (report != null && !uncertain) DiseaseKnowledgeBase.forDisease(diseaseName) else null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Analyzed Leaf Card with Overlaid Diagnosis & Severity
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp),
            shape = RoundedCornerShape(26.dp),
            shadowElevation = 6.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer))
                AsyncImage(
                    model = imageUri,
                    contentDescription = "Photo submitted for this scan",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                // Gradient scrim for crisp overlaid badges and title
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.35f),
                                    0.38f to Color.Transparent,
                                    0.65f to Color.Black.copy(alpha = 0.45f),
                                    1.0f to Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                )

                // Top-left TFLite Badge
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Leaf scan",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = when {
                            uncertain -> "Needs another look"
                            report != null -> "Scan assessment"
                            else -> "Scan status"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                    Text(
                        text = diseaseName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    guidance?.let {
                        Text(
                            text = "${it.category} • ${it.scientificName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // 2. Confidence, Diagnostic Report & Disease Care Sections
        ScanResultDetails(scanResult = scanResult, speechActions = speechActions)

        // 3. Primary Analyze Another CTA Button
        Button(
            onClick = onAnalyzeAnother,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Analyze Another Leaf",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Bottom clearance above floating LiquidGlassBottomBar
        Spacer(modifier = Modifier.height(104.dp))
    }
}

@Composable
fun ScanResultDetails(scanResult: ScanResult?, speechActions: @Composable () -> Unit = {}) {
    val result = scanResult ?: return
    val report = result.diagnosticReport
    val score = result.onDeviceConfidence?.takeIf { it.isFinite() && it in 0f..1f }
    val prediction = result.onDeviceDiagnosis?.takeIf { it.isNotBlank() }
    val uncertain = report?.isUncertain == true || result.quality == "Uncertain"
    val differs = prediction != null && report != null &&
        !prediction.equals(report.diseaseName, ignoreCase = true)
    val formatted = score?.let {
        NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 }.format(it.toDouble())
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (report == null && result.description.isNotBlank()) {
            ResultSectionCard(Icons.Default.Warning, "What happened", listOf(result.description), MaterialTheme.colorScheme.error)
        }
        if (report != null || score != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("On-device model confidence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (prediction != null) {
                        Text("Model prediction: $prediction", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (score != null && formatted != null) {
                        Text(formatted, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        LinearProgressIndicator(
                            progress = { score },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text("How strongly the model favored this match. It is not measured accuracy or disease severity.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("No fresh on-device score is available for this report.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        speechActions()
        if (uncertain || differs) {
            ResultSectionCard(
                icon = Icons.Default.Warning,
                title = if (differs) "Model and report differ" else "The report is uncertain",
                items = listOf("Retake the photo in even light with one leaf filling the guide. Compare several leaves or ask a local crop adviser before acting on this result."),
                accentColor = MaterialTheme.colorScheme.error
            )
        }
        val recommendations = result.recommendations.filter { it.isNotBlank() }.distinct()
        if (recommendations.isNotEmpty() && !uncertain && !differs) {
            ResultSectionCard(Icons.Default.Lightbulb, "What to do next", recommendations, MaterialTheme.colorScheme.primary)
        }
        report?.let {
            DiagnosticReportCard(it, Modifier.fillMaxWidth(),
                showConfidenceAssessment = false, showManagement = !uncertain && !differs)
        }
        if (!uncertain && !differs && result.treatmentOptions.isNotEmpty() && report != null) {
            ResultSectionCard(Icons.Default.LocalHospital, "Treatment options to discuss", result.treatmentOptions, MaterialTheme.colorScheme.primary)
        }
        if (!uncertain && !differs && result.preventionMeasures.isNotEmpty() && report != null) {
            ResultSectionCard(Icons.Default.Shield, "Prevention measures", result.preventionMeasures, MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun ResultSectionCard(
    icon: ImageVector,
    title: String,
    items: List<String>,
    accentColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
