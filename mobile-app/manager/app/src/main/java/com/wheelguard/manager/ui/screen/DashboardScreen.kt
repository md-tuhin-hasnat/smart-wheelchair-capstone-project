package com.wheelguard.manager.ui.screen

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wheelguard.manager.R
import com.wheelguard.manager.data.model.SensorData
import com.wheelguard.manager.ui.component.ClinicalCard
import com.wheelguard.manager.ui.component.MetricWidget
import com.wheelguard.manager.ui.component.StatusAura
import com.wheelguard.manager.ui.viewmodel.DashboardUiState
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
        uiState.statusMessage?.let { message ->
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
            viewModel.consumeStatusMessage()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            "CHAIRAID CLINICAL",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 2.sp
                        )
                    }
                },
                actions = {
                    StatusAura(isActive = uiState.isConnected, modifier = Modifier.padding(end = 16.dp))
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        DashboardContent(
            uiState = uiState,
            onStartMonitoring = viewModel::startMonitoring,
            onStopMonitoring = viewModel::stopMonitoring,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardContent(
    uiState: DashboardUiState,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ── System Status Banner ──────────────────────────────────────────
            SystemStatusBanner(isConnected = uiState.isConnected, isMonitoring = uiState.isMonitoring)

            // ── Primary Controls ──────────────────────────────────────────────
            ClinicalCard(
                accentColor = if (uiState.isMonitoring) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.isMonitoring) "Monitoring Patient" else "Monitoring Standby",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (uiState.isMonitoring) "Analyzing telemetry in real-time" else "Tap Begin to start diagnostics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = if (uiState.isMonitoring) onStopMonitoring else onStartMonitoring,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isMonitoring) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            text = if (uiState.isMonitoring) "TERMINATE" else "BEGIN",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // ── Vital Signs ───────────────────────────────────────────────────
            Text(
                "PATIENT VITALS",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricWidget(
                    title = "Heart Rate",
                    value = "${uiState.sensorData.heartRate}",
                    unit = "BPM",
                    iconRes = R.drawable.ic_medical_pulse,
                    accentColor = Color(0xFFE11D48), // Rose Red
                    modifier = Modifier.weight(1f)
                )
                MetricWidget(
                    title = "Blood Oxygen",
                    value = "${uiState.sensorData.spo2}",
                    unit = "%",
                    iconRes = R.drawable.ic_medical_sp02,
                    accentColor = Color(0xFF0EA5E9), // Sky Blue
                    modifier = Modifier.weight(1f)
                )
            }

            MetricWidget(
                title = "Patient Weight",
                value = String.format("%.1f", uiState.sensorData.weight),
                unit = "KG",
                iconRes = R.drawable.ic_medical_scale,
                accentColor = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.fillMaxWidth()
            )

            // ── Clinical Monitor ──────────────────────────────────────────────
            Text(
                "CLINICAL MONITOR",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )

            VisualMonitor(history = uiState.sensorHistory)

            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SystemStatusBanner(isConnected: Boolean, isMonitoring: Boolean) {
    val bg = if (isConnected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f) 
             else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.1f)
    val color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_medical_wifi),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isConnected) "DEVICE CONNECTED: ESP32-CHAIR-AID" else "DEVICE SEARCHING...",
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun VisualMonitor(history: List<SensorData>) {
    ClinicalCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp),
        title = "Inertial Telemetry",
        accentColor = MaterialTheme.colorScheme.secondary
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MonitorChannelPill("ACCEL", Color(0xFF005EB8))
                MonitorChannelPill("STABILITY", Color(0xFF00BFA5))
            }
            Spacer(Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (history.isEmpty()) return@Canvas
                    
                    val width = size.width
                    val height = size.height
                    val stepX = width / 120f // Fixed window size for visual consistency

                    // Grid
                    drawGrid()

                    // Pulse/EKG Style lines
                    drawHistoryLine(history, stepX, Color(0xFF005EB8), 10f) { it.accX + it.accY + it.accZ }
                    drawHistoryLine(history, stepX, Color(0xFF00BFA5), 10f) { 
                        sqrt(it.accX * it.accX + it.accY * it.accY + it.accZ * it.accZ) 
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGrid() {
    val color = Color.LightGray.copy(alpha = 0.1f)
    val lines = 5
    for (i in 0..lines) {
        val y = (size.height / lines) * i
        drawLine(color, Offset(0f, y), Offset(size.width, y), 1f)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHistoryLine(
    history: List<SensorData>,
    stepX: Float,
    color: Color,
    scale: Float,
    valueSelector: (SensorData) -> Float
) {
    val path = Path()
    val h = size.height
    val center = h / 2f
    
    history.takeLast(120).forEachIndexed { index, data ->
        val x = index * stepX
        val y = center - (valueSelector(data) * scale)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
    )
}

@Composable
private fun MonitorChannelPill(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
