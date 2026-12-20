package com.ml.tomatoscan.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ml.tomatoscan.models.DiagnosticReport

/**
 * Displays a formal diagnostic report card with clean Material 3 styling,
 * tinted icon badges, and parsed bold markdown emphasis.
 */
@Composable
fun DiagnosticReportCard(
    diagnosticReport: DiagnosticReport,
    modifier: Modifier = Modifier,
    showConfidenceAssessment: Boolean = true,
    showManagement: Boolean = true
) {
    val diseaseColor = getDiseaseColor(diagnosticReport.diseaseName, diagnosticReport.isUncertain)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Card Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(diseaseColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (diagnosticReport.isUncertain) Icons.Default.Warning else Icons.Default.Biotech,
                        contentDescription = "Diagnostic Report",
                        tint = diseaseColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Diagnostic Report",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Report source: ${diagnosticReport.aiProvider}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(14.dp))

            // Disease Identification
            DiagnosticSection(
                title = "Disease Identification",
                icon = if (diagnosticReport.diseaseName.contains("Healthy", ignoreCase = true))
                    Icons.Default.CheckCircle else Icons.Default.Warning,
                accentColor = diseaseColor
            ) {
                Text(
                    text = diagnosticReport.diseaseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = diseaseColor
                )
            }

            // Observed Symptoms
            if (diagnosticReport.observedSymptoms.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                DiagnosticSection(
                    title = "Symptoms to compare",
                    icon = Icons.Default.Visibility,
                    accentColor = Color(0xFF1565C0)
                ) {
                    Text(
                        text = parseSimpleMarkdownBold(diagnosticReport.observedSymptoms),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Confidence Assessment
            if (showConfidenceAssessment && diagnosticReport.confidenceLevel.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                DiagnosticSection(
                    title = "Confidence Assessment",
                    icon = Icons.Default.Analytics,
                    accentColor = Color(0xFF2E7D32)
                ) {
                    Text(
                        text = parseSimpleMarkdownBold(diagnosticReport.confidenceLevel),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Management Recommendation
            if (showManagement && diagnosticReport.managementRecommendation.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                DiagnosticSection(
                    title = "Management Recommendation",
                    icon = Icons.Default.LocalHospital,
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = parseSimpleMarkdownBold(diagnosticReport.managementRecommendation),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Complete Analysis Summary
            if (showManagement && showConfidenceAssessment && diagnosticReport.fullReport.isNotBlank() &&
                diagnosticReport.fullReport != diagnosticReport.diseaseName
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Complete Analysis",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = parseSimpleMarkdownBold(diagnosticReport.fullReport),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Renders simple **bold** markdown spans cleanly without displaying raw asterisks.
 */
private fun parseSimpleMarkdownBold(raw: String): AnnotatedString {
    val parts = raw.split("**")
    return buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (index % 2 == 1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(part)
                }
            } else {
                append(part)
            }
        }
    }
}

@Composable
private fun DiagnosticSection(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        content()
    }
}

@Composable
private fun getDiseaseColor(diseaseName: String, isUncertain: Boolean): Color {
    return when {
        isUncertain -> Color(0xFFEF6C00)
        diseaseName.contains("Healthy", ignoreCase = true) -> Color(0xFF2E7D32)
        diseaseName.contains("Early Blight", ignoreCase = true) -> Color(0xFFE65100)
        diseaseName.contains("Late Blight", ignoreCase = true) -> Color(0xFFC62828)
        diseaseName.contains("Leaf Mold", ignoreCase = true) -> Color(0xFF7B1FA2)
        diseaseName.contains("Septoria", ignoreCase = true) -> Color(0xFFAD1457)
        diseaseName.contains("Bacterial", ignoreCase = true) -> Color(0xFF5D4037)
        else -> Color(0xFFC62828)
    }
}
