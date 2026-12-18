package com.ml.tomatoscan.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.ml.tomatoscan.R
import com.ml.tomatoscan.models.ScanResult
import com.ml.tomatoscan.ui.navigation.BottomNavItem
import com.ml.tomatoscan.ui.theme.BotanicalEmerald
import com.ml.tomatoscan.ui.theme.CrimsonDeep
import com.ml.tomatoscan.ui.theme.CrimsonPrimary
import com.ml.tomatoscan.ui.theme.CrimsonPrimaryLight
import com.ml.tomatoscan.ui.theme.HarvestAmber
import com.ml.tomatoscan.ui.theme.StatusHealthy
import com.ml.tomatoscan.ui.theme.StatusModerate
import com.ml.tomatoscan.ui.theme.StatusSevere
import com.ml.tomatoscan.viewmodels.TomatoScanViewModel
import com.ml.tomatoscan.viewmodels.UserViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun DashboardScreen(
    navController: NavController,
    viewModel: TomatoScanViewModel,
    userViewModel: UserViewModel
) {
    val scanHistory by viewModel.scanHistory.collectAsState()
    val userName by userViewModel.userName.collectAsState()
    val userProfilePictureUri by userViewModel.userProfilePictureUri.collectAsState()
    val isHistoryLoading by viewModel.isHistoryLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = { viewModel.refresh() }
    )

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        userViewModel.updateUserProfilePictureUri(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pullRefresh(pullRefreshState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            DashboardHeader(
                userName = userName,
                profilePictureUri = userProfilePictureUri,
                onProfileClick = { imagePickerLauncher.launch("image/*") },
                onQuickScanClick = {
                    viewModel.clearAnalysisState()
                    navController.navigate(BottomNavItem.Analysis.route)
                    viewModel.setDirectCameraMode(true)
                }
            )

            Spacer(modifier = Modifier.height(20.dp))

            Crossfade(
                targetState = isHistoryLoading && scanHistory.isEmpty(),
                label = "dashboard_loading"
            ) { isLoading ->
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 80.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            StatsSection(scanHistory = scanHistory)
                        }

                        DiseaseInformationSection()

                        if (scanHistory.isNotEmpty()) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                RecentScansSection(
                                    navController = navController,
                                    scanHistory = scanHistory,
                                    imageLoader = viewModel.imageLoader
                                )
                            }
                        }

                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            DiseaseDetectionInsights(scanHistory = scanHistory)
                        }

                        // Clearance for the floating Liquid Glass bottom bar
                        Spacer(
                            modifier = Modifier
                                .navigationBarsPadding()
                                .height(112.dp)
                        )
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            backgroundColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun DashboardHeader(
    userName: String,
    profilePictureUri: String?,
    onProfileClick: () -> Unit,
    onQuickScanClick: () -> Unit = {}
) {
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isVisible = true }

    val currentDate = remember {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())
    }
    val (greeting, icon) = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..11 -> "Good Morning" to Icons.Default.WbSunny
            in 12..17 -> "Good Afternoon" to Icons.Default.WbSunny
            else -> "Good Evening" to Icons.Default.Nightlight
        }
    }

    val headerShape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(headerShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        CrimsonDeep,
                        CrimsonPrimary,
                        CrimsonPrimaryLight
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 700f)
                )
            )
    ) {
        // Soft ambient botanical glass circles in header background
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.width * 0.36f,
                center = Offset(size.width * 0.92f, size.height * 0.14f)
            )
            drawCircle(
                color = BotanicalEmerald.copy(alpha = 0.22f),
                radius = size.width * 0.28f,
                center = Offset(size.width * 0.08f, size.height * 0.92f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            AnimatedVisibility(
                visible = isVisible,
                enter = fadeIn(tween(450)) + slideInVertically(initialOffsetY = { -24 }, animationSpec = tween(450))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        // Frosted date pill
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.30f),
                                    shape = RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = currentDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$greeting,",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Text(
                            text = userName.ifBlank { "Grower" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Glass-ringed user avatar
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(
                                width = 2.dp,
                                color = Color.White.copy(alpha = 0.72f),
                                shape = CircleShape
                            )
                            .clickable { onProfileClick() }
                            .padding(3.dp)
                    ) {
                        AsyncImage(
                            model = profilePictureUri ?: R.drawable.ic_launcher_foreground,
                            contentDescription = "User Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Frosted Liquid-Glass Quick Scan Hero Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.55f),
                                Color.White.copy(alpha = 0.15f)
                            )
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .clickable { onQuickScanClick() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.tomato_leaf),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Diagnose Tomato Leaf",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Instant YOLOv11 + Gemini AI check",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Scan",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CrimsonPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsSection(scanHistory: List<ScanResult>) {
    val totalScans = scanHistory.size
    val lastScanDate = if (scanHistory.isNotEmpty()) {
        SimpleDateFormat("MMM d", Locale.getDefault())
            .format(scanHistory.maxByOrNull { it.timestamp }!!.timestamp)
    } else {
        "—"
    }
    val averageQuality = if (scanHistory.isNotEmpty()) {
        val qualityScore = scanHistory.map {
            when (it.quality) {
                "Excellent" -> 4
                "Good" -> 3
                "Fair" -> 2
                "Poor" -> 1
                else -> 0
            }
        }.sum()
        val avg = qualityScore.toFloat() / totalScans
        "%.1f".format(avg)
    } else {
        "—"
    }

    Column {
        Text(
            text = "Overview",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                title = "Total Scans",
                value = totalScans.toString(),
                icon = Icons.Default.CheckCircle,
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = "Avg Score",
                value = if (averageQuality == "—") "—" else "$averageQuality/4",
                icon = Icons.Default.Star,
                accentColor = BotanicalEmerald,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = "Last Scan",
                value = lastScanDate,
                icon = Icons.Default.Schedule,
                accentColor = HarvestAmber,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector = Icons.Default.CheckCircle,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class TomatoDisease(
    val name: String,
    val description: String,
    val symptoms: String,
    val severity: DiseaseSeverity,
    val icon: ImageVector,
    @DrawableRes val imageRes: Int,
    val detailedSymptoms: List<String>,
    val causes: List<String>,
    val prevention: List<String>,
    val treatment: List<String>,
    val progressionStages: List<String>,
    val optimalConditions: String
)

enum class DiseaseSeverity {
    LOW, MEDIUM, HIGH, CRITICAL
}

@Composable
fun DiseaseInformationSection() {
    var selectedDisease by remember { mutableStateOf<TomatoDisease?>(null) }

    val diseases = remember {
        listOf(
            TomatoDisease(
                name = "Early Blight",
                description = "Fungal disease causing dark spots with concentric target-like rings on lower leaves.",
                symptoms = "Brown target rings, yellowing leaves",
                severity = DiseaseSeverity.MEDIUM,
                icon = Icons.Default.Warning,
                imageRes = R.drawable.disease_early_blight,
                detailedSymptoms = listOf(
                    "Dark brown spots with concentric rings (target-like appearance)",
                    "Yellowing of leaves starting from bottom of plant",
                    "Spots may have yellow halos around them",
                    "Leaves eventually turn brown and drop off",
                    "Stems and fruit can also be affected"
                ),
                causes = listOf(
                    "Alternaria solani fungus",
                    "High humidity and warm temperatures",
                    "Poor air circulation",
                    "Overhead watering",
                    "Plant stress from drought or nutrient deficiency"
                ),
                prevention = listOf(
                    "Ensure good air circulation around plants",
                    "Water at soil level, avoid wetting leaves",
                    "Apply mulch to prevent soil splash",
                    "Rotate crops annually",
                    "Remove infected plant debris"
                ),
                treatment = listOf(
                    "Apply copper-based fungicides",
                    "Use organic neem oil treatments",
                    "Remove affected leaves immediately",
                    "Improve air circulation",
                    "Reduce watering frequency"
                ),
                progressionStages = listOf(
                    "Small dark spots appear on lower leaves",
                    "Spots develop concentric rings",
                    "Yellowing spreads around spots",
                    "Leaves turn brown and drop",
                    "Disease moves up the plant"
                ),
                optimalConditions = "Maintain humidity below 85%, ensure good air circulation, and water at soil level to prevent this disease."
            ),
            TomatoDisease(
                name = "Late Blight",
                description = "Destructive fungal-like pathogen capable of collapsing entire tomato crops rapidly.",
                symptoms = "Water-soaked lesions, white fuzzy undersides",
                severity = DiseaseSeverity.CRITICAL,
                icon = Icons.Default.Dangerous,
                imageRes = R.drawable.disease_late_blight,
                detailedSymptoms = listOf(
                    "Water-soaked lesions on leaves and stems",
                    "White fuzzy growth on undersides of leaves",
                    "Rapid browning and death of affected tissue",
                    "Dark brown to black lesions on fruit",
                    "Entire plants can die within days"
                ),
                causes = listOf(
                    "Phytophthora infestans pathogen",
                    "Cool, wet weather conditions",
                    "High humidity (above 90%)",
                    "Temperature range of 60-70°F",
                    "Poor air circulation"
                ),
                prevention = listOf(
                    "Choose resistant varieties",
                    "Ensure excellent drainage",
                    "Provide good air circulation",
                    "Avoid overhead watering",
                    "Apply preventive fungicides in wet weather"
                ),
                treatment = listOf(
                    "Remove infected plants immediately",
                    "Apply copper-based fungicides",
                    "Improve air circulation",
                    "Reduce humidity around plants",
                    "Consider destroying severely affected plants"
                ),
                progressionStages = listOf(
                    "Water-soaked spots appear on leaves",
                    "White fuzzy growth develops",
                    "Lesions turn brown and expand rapidly",
                    "Stems and fruit become infected",
                    "Plant death can occur within 1-2 weeks"
                ),
                optimalConditions = "Keep humidity below 90%, ensure excellent drainage, and provide good air circulation to prevent this devastating disease."
            ),
            TomatoDisease(
                name = "Bacterial Spot",
                description = "Bacterial infection producing dark water-soaked specks with yellow halos.",
                symptoms = "Dark specks with yellow halos, leaf drop",
                severity = DiseaseSeverity.MEDIUM,
                icon = Icons.Default.Circle,
                imageRes = R.drawable.disease_bacterial_spot,
                detailedSymptoms = listOf(
                    "Small, dark brown to black spots on leaves",
                    "Yellow halos around spots",
                    "Spots may have raised or sunken centers",
                    "Leaf yellowing and premature drop",
                    "Fruit develops small, raised, dark spots"
                ),
                causes = listOf(
                    "Xanthomonas bacteria species",
                    "Warm, humid weather conditions",
                    "Overhead watering and rain splash",
                    "Wounds from insects or pruning",
                    "Contaminated seeds or transplants"
                ),
                prevention = listOf(
                    "Use certified disease-free seeds",
                    "Avoid overhead watering",
                    "Provide good air circulation",
                    "Disinfect tools between plants",
                    "Remove infected plant debris"
                ),
                treatment = listOf(
                    "Apply copper-based bactericides",
                    "Remove infected leaves and fruit",
                    "Improve air circulation",
                    "Avoid working with wet plants",
                    "Use drip irrigation instead of sprinklers"
                ),
                progressionStages = listOf(
                    "Small water-soaked spots appear",
                    "Spots turn dark brown to black",
                    "Yellow halos develop around spots",
                    "Leaves yellow and drop prematurely",
                    "Fruit develops characteristic scab-like spots"
                ),
                optimalConditions = "Maintain good air circulation, avoid overhead watering, and keep humidity levels moderate to prevent bacterial infections."
            ),
            TomatoDisease(
                name = "Mosaic Virus",
                description = "Viral disease causing mottled yellow-green foliage and distorted leaf growth.",
                symptoms = "Mottled yellow/green leaves, stunted growth",
                severity = DiseaseSeverity.HIGH,
                icon = Icons.Default.Texture,
                imageRes = R.drawable.disease_mosaic_virus,
                detailedSymptoms = listOf(
                    "Mottled yellow and green patterns on leaves",
                    "Stunted plant growth",
                    "Distorted, curled, or puckered leaves",
                    "Reduced fruit size and yield",
                    "Mosaic patterns may appear on fruit"
                ),
                causes = listOf(
                    "Tobacco Mosaic Virus (TMV) or related viruses",
                    "Transmission through infected tools",
                    "Handling by smokers or tobacco users",
                    "Infected transplants or seeds",
                    "Mechanical transmission during cultivation"
                ),
                prevention = listOf(
                    "Use virus-free certified seeds and transplants",
                    "Disinfect tools with 10% bleach solution",
                    "Wash hands thoroughly before handling plants",
                    "Avoid smoking near tomato plants",
                    "Remove infected plants immediately"
                ),
                treatment = listOf(
                    "No cure available - remove infected plants",
                    "Disinfect all tools and equipment",
                    "Control aphids and other vectors",
                    "Plant resistant varieties",
                    "Maintain good garden hygiene"
                ),
                progressionStages = listOf(
                    "Light and dark green mottling appears",
                    "Leaf distortion becomes more pronounced",
                    "Plant growth slows significantly",
                    "Fruit development is affected",
                    "Overall plant vigor declines"
                ),
                optimalConditions = "Practice strict hygiene, use certified disease-free plants, and avoid tobacco products near tomatoes to prevent viral infections."
            ),
            TomatoDisease(
                name = "Septoria Leaf Spot",
                description = "Fungal leaf spot characterized by tiny circular gray lesions with dark borders.",
                symptoms = "Small gray circular spots, dark centers",
                severity = DiseaseSeverity.MEDIUM,
                icon = Icons.Default.FiberManualRecord,
                imageRes = R.drawable.disease_septoria_leaf_spot,
                detailedSymptoms = listOf(
                    "Small, circular spots with dark centers",
                    "Gray to brown spots with dark borders",
                    "Tiny black specks (fruiting bodies) in spot centers",
                    "Yellowing of leaves around spots",
                    "Lower leaves affected first, progressing upward"
                ),
                causes = listOf(
                    "Septoria lycopersici fungus",
                    "Warm, humid weather conditions",
                    "Overhead watering and rain splash",
                    "Poor air circulation",
                    "Infected plant debris in soil"
                ),
                prevention = listOf(
                    "Ensure good air circulation",
                    "Water at soil level",
                    "Apply mulch to prevent soil splash",
                    "Remove lower leaves touching ground",
                    "Clean up plant debris in fall"
                ),
                treatment = listOf(
                    "Apply fungicides containing chlorothalonil",
                    "Remove affected leaves immediately",
                    "Improve air circulation around plants",
                    "Reduce watering frequency",
                    "Apply organic copper sprays"
                ),
                progressionStages = listOf(
                    "Small spots appear on lower leaves",
                    "Spots develop dark centers with gray borders",
                    "Black fruiting bodies form in centers",
                    "Leaves yellow and drop from bottom up",
                    "Disease progresses up the plant"
                ),
                optimalConditions = "Maintain good air circulation, avoid overhead watering, and remove lower leaves to prevent this common fungal disease."
            )
        )
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Disease Field Guide",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Tap any condition for symptoms & care",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(diseases) { disease ->
                DiseaseCard(
                    disease = disease,
                    onClick = { selectedDisease = disease }
                )
            }
        }
    }

    selectedDisease?.let { disease ->
        DiseaseDetailDialog(
            disease = disease,
            onDismiss = { selectedDisease = null }
        )
    }
}

@Composable
fun DiseaseCard(
    disease: TomatoDisease,
    onClick: () -> Unit = {}
) {
    val severityColor = when (disease.severity) {
        DiseaseSeverity.LOW -> StatusHealthy
        DiseaseSeverity.MEDIUM -> HarvestAmber
        DiseaseSeverity.HIGH -> StatusModerate
        DiseaseSeverity.CRITICAL -> StatusSevere
    }
    val severityText = when (disease.severity) {
        DiseaseSeverity.LOW -> "Low Risk"
        DiseaseSeverity.MEDIUM -> "Medium"
        DiseaseSeverity.HIGH -> "High Risk"
        DiseaseSeverity.CRITICAL -> "Critical"
    }

    Surface(
        modifier = Modifier
            .width(236.dp)
            .semantics {
                contentDescription = "Disease information card for ${disease.name}. Tap for detailed information."
            }
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                Image(
                    painter = painterResource(id = disease.imageRes),
                    contentDescription = "${disease.name} affected leaf",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Subtle bottom scrim for smooth visual transition
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                            )
                        )
                )
                // Frosted glass severity chip
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, severityColor.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(severityColor)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = severityText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = disease.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = disease.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "View treatment guide",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DiseaseDetectionInsights(scanHistory: List<ScanResult>) {
    val diseaseCounts = scanHistory.groupingBy { it.diseaseDetected }.eachCount()
    val totalScans = scanHistory.size
    val healthyCount = diseaseCounts["Healthy"] ?: 0
    val healthyRatio = if (totalScans > 0) healthyCount.toFloat() / totalScans else 0f
    val healthyPercentage = (healthyRatio * 100).toInt()
    val animatedRatio by animateFloatAsState(
        targetValue = healthyRatio,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "health_ring_ratio"
    )

    val mostCommonDisease = diseaseCounts.filter { it.key != "Healthy" }.maxByOrNull { it.value }
    val recentScans = scanHistory.takeLast(5)
    val recentHealthyCount = recentScans.count { it.diseaseDetected == "Healthy" }
    val trendText = when {
        recentScans.isEmpty() -> "No recent scans"
        recentHealthyCount >= 4 -> "Strong healthy trend"
        recentHealthyCount >= 2 -> "Moderate health trend"
        else -> "Requires attention"
    }

    val ringColor = when {
        healthyPercentage >= 70 -> StatusHealthy
        healthyPercentage >= 40 -> HarvestAmber
        else -> StatusSevere
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Crop Health Insights",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (totalScans > 0) {
                // Overall Health Score with Canvas Ring
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Overall Health Score",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$healthyCount of $totalScans scanned leaves healthy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = BotanicalEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = trendText,
                                style = MaterialTheme.typography.labelMedium,
                                color = BotanicalEmerald,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        modifier = Modifier.size(72.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val trackColor = MaterialTheme.colorScheme.outlineVariant
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 7.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = ringColor,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedRatio,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "$healthyPercentage%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ringColor
                        )
                    }
                }

                if (mostCommonDisease != null && mostCommonDisease.value > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Most Frequent Detection",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${mostCommonDisease.key} (${mostCommonDisease.value} cases)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (diseaseCounts.size > 1) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Detection Breakdown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    diseaseCounts.entries.sortedByDescending { it.value }.forEach { entry ->
                        val ratio = entry.value.toFloat() / totalScans
                        val percentage = (ratio * 100).toInt()
                        val barColor = if (entry.key == "Healthy") StatusHealthy else MaterialTheme.colorScheme.primary
                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.key,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${entry.value} ($percentage%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Analytics,
                            contentDescription = "No data",
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No scan insights yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap the scan orb below to diagnose your first tomato leaf.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun DiseaseDetailDialog(
    disease: TomatoDisease,
    onDismiss: () -> Unit
) {
    val severityColor = when (disease.severity) {
        DiseaseSeverity.LOW -> StatusHealthy
        DiseaseSeverity.MEDIUM -> HarvestAmber
        DiseaseSeverity.HIGH -> StatusModerate
        DiseaseSeverity.CRITICAL -> StatusSevere
    }
    val severityText = when (disease.severity) {
        DiseaseSeverity.LOW -> "Low Risk"
        DiseaseSeverity.MEDIUM -> "Medium Risk"
        DiseaseSeverity.HIGH -> "High Risk"
        DiseaseSeverity.CRITICAL -> "Critical Risk"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    Image(
                        painter = painterResource(id = disease.imageRes),
                        contentDescription = "${disease.name} affected leaf",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.70f)
                                    )
                                )
                            )
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.50f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close dialog",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = severityColor
                        ) {
                            Text(
                                text = severityText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = disease.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = disease.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    DiseaseDetailSection(
                        title = "Detailed Symptoms",
                        items = disease.detailedSymptoms,
                        icon = Icons.Default.Visibility
                    )
                    DiseaseDetailSection(
                        title = "Causes",
                        items = disease.causes,
                        icon = Icons.Default.Science
                    )
                    DiseaseDetailSection(
                        title = "Prevention Methods",
                        items = disease.prevention,
                        icon = Icons.Default.Shield
                    )
                    DiseaseDetailSection(
                        title = "Treatment Options",
                        items = disease.treatment,
                        icon = Icons.Default.LocalHospital
                    )
                    DiseaseDetailSection(
                        title = "Disease Progression",
                        items = disease.progressionStages,
                        icon = Icons.Default.Timeline
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = BotanicalEmerald.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, BotanicalEmerald.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Eco,
                                    contentDescription = null,
                                    tint = BotanicalEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Optimal Growing Conditions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = disease.optimalConditions,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiseaseDetailSection(
    title: String,
    items: List<String>,
    icon: ImageVector
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (index < items.size - 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}
