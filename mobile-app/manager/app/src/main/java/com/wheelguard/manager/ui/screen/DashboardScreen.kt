package com.wheelguard.manager.ui.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wheelguard.manager.data.model.SensorData
import com.wheelguard.manager.ui.viewmodel.DashboardViewModel
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.consumeStatusMessage()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "ChairAid",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    )
                },
                actions = {
                    if (!uiState.isConnected) {
                        FilledTonalButton(
                            onClick = viewModel::reconnectBluetooth,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.padding(end = 12.dp).height(36.dp)
                        ) {
                            Icon(
                                Icons.Outlined.BluetoothSearching,
                                contentDescription = "Connect",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Connect",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF10B981).copy(alpha = 0.15f),
                            modifier = Modifier.padding(end = 16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                                val alpha by infiniteTransition.animateFloat(
                                    initialValue = 0.3f, targetValue = 1f,
                                    animationSpec = infiniteRepeatable(tween(1000), RepeatMode.Reverse),
                                    label = "pulseAlpha"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF10B981).copy(alpha = alpha))
                                )
                                Text(
                                    "Connected",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF059669) // Darker green for text
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Hero: Monitoring Control ──
            MonitoringHeroCard(
                isMonitoring = uiState.isMonitoring,
                onStart = viewModel::startMonitoring,
                onStop = viewModel::stopMonitoring
            )

            // ── Vital Signs Grid ──
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionHeader("Vital Signs", Icons.Outlined.MonitorHeart)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    VitalCard(
                        label = "Heart Rate",
                        value = "${uiState.sensorData.heartRate}",
                        unit = "BPM",
                        icon = Icons.Outlined.Favorite,
                        accentColor = Color(0xFFE11D48),
                        modifier = Modifier.weight(1f).aspectRatio(1.1f)
                    )
                    VitalCard(
                        label = "SpO₂",
                        value = "${uiState.sensorData.spo2}",
                        unit = "%",
                        icon = Icons.Outlined.Bloodtype,
                        accentColor = Color(0xFF0EA5E9),
                        modifier = Modifier.weight(1f).aspectRatio(1.1f)
                    )
                }
                VitalCard(
                    label = "Weight Load",
                    value = String.format("%.2f", uiState.sensorData.weight / 1000f),
                    unit = "kg",
                    icon = Icons.Outlined.FitnessCenter,
                    accentColor = Color(0xFF8B5CF6),
                    modifier = Modifier.fillMaxWidth(),
                    isHorizontal = true
                )
            }

            // ── Telemetry Area Chart ──
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionHeader("Inertial Telemetry", Icons.Outlined.Timeline)
                TelemetryChart(history = uiState.sensorHistory)
            }

            Spacer(Modifier.height(40.dp))
        }
    }
}

// ─── Monitoring Hero Card ────────────────────────────────────────────────────

@Composable
private fun MonitoringHeroCard(
    isMonitoring: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "heroPulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
        label = "heroGlow"
    )

    val gradientBrush = if (isMonitoring) {
        Brush.linearGradient(listOf(Color(0xFF059669), Color(0xFF34D399)))
    } else {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainer
            )
        )
    }

    val contentColor = if (isMonitoring) Color.White else MaterialTheme.colorScheme.onSurface
    val shadowColor = if (isMonitoring) Color(0xFF059669).copy(alpha = glowAlpha * 0.5f) else Color.Transparent

    Surface(
        shape = RoundedCornerShape(32.dp),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isMonitoring) 24.dp else 4.dp,
                shape = RoundedCornerShape(32.dp),
                spotColor = shadowColor,
                ambientColor = shadowColor
            ),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .background(gradientBrush)
                .padding(28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Large Icon Button
                Surface(
                    onClick = if (isMonitoring) onStop else onStart,
                    shape = CircleShape,
                    color = if (isMonitoring) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isMonitoring) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = if (isMonitoring) "Stop" else "Start",
                            tint = if (isMonitoring) Color.White else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (isMonitoring) "Protection Active" else "System Idle",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = contentColor
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (isMonitoring) "Real-time fall detection is securing the user." 
                        else "Tap to activate fall detection monitoring.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

// ─── Vital Card (Premium Glass Style) ────────────────────────────────────────

@Composable
private fun VitalCard(
    label: String,
    value: String,
    unit: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    isHorizontal: Boolean = false
) {
    val vectorPainter = rememberVectorPainter(icon)
    
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Watermark Icon in background
            Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                translate(
                    left = size.width - 60.dp.toPx(),
                    top = if (isHorizontal) (size.height / 2f) - 30.dp.toPx() else size.height - 60.dp.toPx()
                ) {
                    with(vectorPainter) {
                        draw(
                            size = Size(60.dp.toPx(), 60.dp.toPx()),
                            alpha = 0.05f // very subtle watermark
                        )
                    }
                }
            }

            if (isHorizontal) {
                Row(
                    modifier = Modifier.padding(20.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null, tint = accentColor, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            value,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            unit,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(20.dp).fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = accentColor, modifier = Modifier.size(20.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                value,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                unit,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Premium Area Chart ──────────────────────────────────────────────────────

@Composable
private fun TelemetryChart(history: List<SensorData>) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                ChannelLegend("Motion", Color(0xFF6366F1))
                ChannelLegend("Impact", Color(0xFFF43F5E))
            }
            Spacer(Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (history.isEmpty()) return@Canvas
                    
                    val stepX = size.width / 120f
                    drawGrid()
                    
                    // Draw filled Area Chart for Magnitude (Impact)
                    drawAreaChart(
                        history = history,
                        stepX = stepX,
                        lineColor = Color(0xFFF43F5E),
                        scale = 10f,
                        selector = { sqrt(it.accX * it.accX + it.accY * it.accY + it.accZ * it.accZ) }
                    )
                    
                    // Draw Line Chart for raw Acceleration (Motion)
                    drawAreaChart(
                        history = history,
                        stepX = stepX,
                        lineColor = Color(0xFF6366F1),
                        scale = 10f,
                        fillAlpha = 0.05f, // very light fill
                        selector = { it.accX + it.accY + it.accZ }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelLegend(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(
            label, 
            style = MaterialTheme.typography.labelMedium, 
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ─── Section Header ──────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

// ─── Drawing Helpers ─────────────────────────────────────────────────────────

private fun DrawScope.drawGrid() {
    val color = Color.LightGray.copy(alpha = 0.15f)
    for (i in 0..4) {
        val y = (size.height / 4) * i
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}

private fun DrawScope.drawAreaChart(
    history: List<SensorData>,
    stepX: Float,
    lineColor: Color,
    scale: Float,
    fillAlpha: Float = 0.2f,
    selector: (SensorData) -> Float
) {
    val path = Path()
    val center = size.height / 2f
    val dataSubset = history.takeLast(120)
    
    // Create the line path
    dataSubset.forEachIndexed { i, data ->
        val x = i * stepX
        val y = center - (selector(data) * scale)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    
    // Draw the gradient area under the line
    val fillPath = Path().apply {
        addPath(path)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    
    val brush = Brush.verticalGradient(
        colors = listOf(lineColor.copy(alpha = fillAlpha), Color.Transparent),
        startY = 0f,
        endY = size.height
    )
    
    drawPath(path = fillPath, brush = brush)
    
    // Draw the stroke
    drawPath(
        path = path, 
        color = lineColor, 
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )
}
