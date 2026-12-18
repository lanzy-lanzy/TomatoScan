package com.ml.tomatoscan.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ml.tomatoscan.ui.navigation.BottomNavItem
import com.ml.tomatoscan.ui.theme.CrimsonDeep
import com.ml.tomatoscan.ui.theme.CrimsonPrimary
import com.ml.tomatoscan.ui.theme.CrimsonPrimaryLight

/**
 * Floating Liquid Glass bottom navigation dock with specular Fresnel rim lighting,
 * refractive top sheen, animated liquid droplet active tab pill, and a center
 * elevated glass-lens Scan Orb.
 */
@Composable
fun LiquidGlassBottomBar(
    items: List<BottomNavItem>,
    currentRoute: String?,
    onItemSelected: (BottomNavItem) -> Unit,
    onScanClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val capsuleShape = RoundedCornerShape(36.dp)
    val isScanSelected = currentRoute == BottomNavItem.Analysis.route

    // Multi-layered liquid glass colors tuned for light & dark themes
    val glassFillBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xD925342C), // Luminous frosted top
                Color(0xC2141E19), // Deep translucent body
                Color(0xD41B2720)  // Subtle bottom bounce
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xE8FFFFFF), // Crisp frosted specular top
                Color(0xCCF3F7F3), // Translucent alabaster body
                Color(0xDCF7FAF7)  // Soft bottom reflection
            )
        )
    }

    val fresnelBorderBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f),
                Color(0xFF4ADE80).copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.08f),
                Color(0xFFFF6B57).copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.28f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                Color(0xFF1E7A46).copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.45f),
                Color(0xFFD93829).copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.85f)
            )
        )
    }

    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.70f)
    } else {
        Color(0xFF0E2A19).copy(alpha = 0.18f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Main Floating Liquid Glass Capsule
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .shadow(
                    elevation = 22.dp,
                    shape = capsuleShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
                .clip(capsuleShape)
                .background(brush = glassFillBrush)
                .border(
                    width = 1.25.dp,
                    brush = fresnelBorderBrush,
                    shape = capsuleShape
                )
        ) {
            // Refractive specular sheen & subtle chromatic caustic inside the glass capsule
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Top curved specular gloss band
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.18f else 0.72f),
                            Color.White.copy(alpha = if (isDark) 0.03f else 0.14f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.48f
                    ),
                    topLeft = Offset(size.width * 0.04f, 2f),
                    size = Size(size.width * 0.92f, size.height * 0.44f),
                    cornerRadius = CornerRadius(size.height * 0.44f, size.height * 0.44f)
                )

                // Soft radial center light bloom behind the scan orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrimsonPrimaryLight.copy(alpha = if (isDark) 0.16f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height * 0.15f),
                        radius = size.width * 0.22f
                    ),
                    center = Offset(size.width / 2f, size.height * 0.15f),
                    radius = size.width * 0.22f
                )
            }

            // Navigation Items Row with centered gap for the floating Scan Orb
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                items.forEachIndexed { index, item ->
                    if (index == 2) {
                        // Reserve crisp space for the center elevated Scan Orb
                        Spacer(modifier = Modifier.width(72.dp))
                    }
                    LiquidGlassNavItem(
                        item = item,
                        isSelected = currentRoute == item.route,
                        isDark = isDark,
                        onClick = { onItemSelected(item) }
                    )
                }
            }
        }

        // Center Elevated Liquid-Glass Scan Orb
        LiquidScanOrb(
            isSelected = isScanSelected,
            isDark = isDark,
            onClick = onScanClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-14).dp)
        )
    }
}

@Composable
private fun RowScope.LiquidGlassNavItem(
    item: BottomNavItem,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val pillScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.72f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "liquid_pill_scale"
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "liquid_pill_alpha"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nav_icon_scale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.68f else 0.62f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "nav_content_color"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Liquid Droplet Active Pill
        if (pillAlpha > 0.01f) {
            val pillShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 8.dp)
                    .fillMaxSize()
                    .scale(pillScale)
                    .clip(pillShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f * pillAlpha),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f * pillAlpha)
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.85f * pillAlpha),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f * pillAlpha)
                                )
                            }
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isDark) 0.30f else 0.90f) * pillAlpha),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f * pillAlpha)
                            )
                        ),
                        shape = pillShape
                    )
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val iconModifier = Modifier
                .size(23.dp)
                .scale(iconScale)

            if (item.icon != null) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = stringResource(id = item.titleRes),
                    tint = contentColor,
                    modifier = iconModifier
                )
            } else if (item.drawableRes != null) {
                Icon(
                    painter = painterResource(id = item.drawableRes),
                    contentDescription = stringResource(id = item.titleRes),
                    tint = contentColor,
                    modifier = iconModifier
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = stringResource(id = item.titleRes),
                fontSize = 10.5.sp,
                lineHeight = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiquidScanOrb(
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val orbScale by animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "orb_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse_alpha"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier.size(72.dp),
        contentAlignment = Alignment.Center
    ) {
        // Pulsing ambient glass halo when active
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(CrimsonPrimaryLight.copy(alpha = pulseAlpha))
            )
        }

        // Translucent frosted cradle ring
        Box(
            modifier = Modifier
                .size(68.dp)
                .scale(orbScale)
                .clip(CircleShape)
                .background(
                    if (isDark) Color(0x6616211B) else Color(0x99FFFFFF)
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = if (isDark) 0.25f else 0.75f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Core Liquid-Glass Crimson Orb
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = CircleShape,
                        ambientColor = CrimsonPrimary.copy(alpha = 0.55f),
                        spotColor = CrimsonPrimary.copy(alpha = 0.55f)
                    )
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                CrimsonPrimaryLight,
                                CrimsonPrimary,
                                CrimsonDeep
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(140f, 140f)
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.72f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Glossy top-half liquid glass reflection crescent
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawOval(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.0f)
                            )
                        ),
                        topLeft = Offset(size.width * 0.16f, size.height * 0.06f),
                        size = Size(size.width * 0.68f, size.height * 0.36f)
                    )
                }

                if (BottomNavItem.Analysis.icon != null) {
                    Icon(
                        imageVector = BottomNavItem.Analysis.icon,
                        contentDescription = stringResource(id = BottomNavItem.Analysis.titleRes),
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                } else if (BottomNavItem.Analysis.drawableRes != null) {
                    Icon(
                        painter = painterResource(id = BottomNavItem.Analysis.drawableRes),
                        contentDescription = stringResource(id = BottomNavItem.Analysis.titleRes),
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}
