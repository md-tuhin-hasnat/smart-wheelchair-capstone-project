package com.wheelguard.manager.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.app.AlarmManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.app.NotificationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.wheelguard.manager.data.repository.ThemeMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wheelguard.manager.R
import com.wheelguard.manager.ui.theme.ChairAidColors
import com.wheelguard.manager.ui.viewmodel.SettingsUiState
import com.wheelguard.manager.ui.viewmodel.SettingsViewModel
import com.wheelguard.manager.ui.component.ClinicalCard
import com.wheelguard.manager.ui.component.StatusAura

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToDev: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val requestPermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            viewModel.fetchPairedDevices()
        }
    }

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
                    Text(
                        "SYSTEM CONFIGURATION",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        SettingsContent(
            uiState = uiState,
            onRefreshClick = {
                val permissionsToRequest = mutableListOf<String>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
                }

                val ungrantedPermissions = permissionsToRequest.filter {
                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                }

                if (ungrantedPermissions.isEmpty()) {
                    viewModel.fetchPairedDevices()
                } else {
                    requestPermissionsLauncher.launch(ungrantedPermissions.toTypedArray())
                }
            },
            onDeviceClick = viewModel::connectDevice,
            onDisconnectClick = viewModel::disconnect,
            onThemeChange = viewModel::setTheme,
            onTare = viewModel::tare,
            onCalibrate = viewModel::calibrate,
            onDevClick = onNavigateToDev,
            modifier = modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun SettingsContent(
    uiState: SettingsUiState,
    onRefreshClick: () -> Unit,
    onDeviceClick: (BluetoothDevice) -> Unit,
    onDisconnectClick: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onTare: () -> Unit,
    onCalibrate: (Float) -> Unit,
    onDevClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Clinical Interface Section
        ClinicalCard(title = "Clinical Interface", iconRes = R.mipmap.ic_launcher_foreground) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    ThemeMode.SYSTEM to "System",
                    ThemeMode.LIGHT to "Clinical Light",
                    ThemeMode.DARK to "Night Shift"
                ).forEach { (mode, label) ->
                    val isSelected = uiState.themeMode == mode
                    FilterChip(
                        selected = isSelected,
                        onClick = { onThemeChange(mode) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }

        // Connectivity Section
        ClinicalCard(title = "Clinical Connection", iconRes = R.drawable.ic_medical_wifi) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusAura(isActive = uiState.isConnected)
                Text(
                    text = if (uiState.isConnected) "LINK ACTIVE: ${uiState.connectedDeviceName}" else "LINK OFFLINE",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (uiState.isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            
            Spacer(Modifier.height(16.dp))

            if (uiState.isConnected) {
                OutlinedButton(
                    onClick = onDisconnectClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("TERMINATE CONNECTION")
                }
            } else {
                Button(
                    onClick = onRefreshClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SCAN FOR PATIENT DEVICES")
                }
            }

            if (uiState.pairedDevices.isNotEmpty() && !uiState.isConnected) {
                Spacer(Modifier.height(16.dp))
                Text("PAIRED TERMINALS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                uiState.pairedDevices.forEach { device ->
                    @SuppressLint("MissingPermission")
                    val name = device.name ?: device.address
                    ListItem(
                        headlineContent = { Text(name, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text(device.address, style = MaterialTheme.typography.bodySmall) },
                        trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                        modifier = Modifier.clickable { onDeviceClick(device) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
        }

        // Diagnostics Section
        ClinicalCard(title = "System Diagnostics", iconRes = R.drawable.ic_medical_pulse) {
            val powerManager = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            val alarmManager = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
            
            var canDrawOverlays by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(context)) }
            var isIgnoringBattery by remember { mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName)) }
            var canScheduleAlarms by remember { mutableStateOf(if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true) }
            
            val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            var canUseFullScreen by remember { mutableStateOf(if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) notificationManager.canUseFullScreenIntent() else true) }

            LaunchedEffect(Unit) {
                while(true) {
                    canDrawOverlays = android.provider.Settings.canDrawOverlays(context)
                    isIgnoringBattery = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                    canScheduleAlarms = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true
                    canUseFullScreen = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) notificationManager.canUseFullScreenIntent() else true
                    kotlinx.coroutines.delay(2000)
                }
            }

            Text(
                "Critical permissions for background monitoring:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            DiagnosticItem("Display Overlays", canDrawOverlays) {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            }
            DiagnosticItem("Battery Exemption", isIgnoringBattery) {
                try {
                    val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                DiagnosticItem("Exact Alarms", canScheduleAlarms) {
                    context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    })
                }
            }
        }

        // Hardware Calibration Section
        ClinicalCard(title = "Surgical Calibration", iconRes = R.drawable.ic_medical_scale) {
            CalibrationContent(onTare = onTare, onCalibrate = onCalibrate)
        }

        // Advanced Diagnostics
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            TextButton(
                onClick = onDevClick,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.tertiary)
            ) {
                Icon(Icons.Filled.BugReport, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("ADVANCED DIAGNOSTICS", fontWeight = FontWeight.Bold)
            }
            
            Spacer(Modifier.height(20.dp))
            SectionLabel("System Info")
            InfoRow("Software Version", "1.0.0-CLINICAL")
            InfoRow("Inference Engine", "LiteRT v2.1.0")
        }
        
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun DiagnosticItem(title: String, isOk: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = if (isOk) Icons.Filled.CheckCircle else Icons.Filled.Error,
                contentDescription = null,
                tint = if (isOk) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Text(title, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun CalibrationContent(onTare: () -> Unit, onCalibrate: (Float) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }
    var weightInput by remember { mutableStateOf("") }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Clinical Calibration") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Apply a known mass and enter its value in grams.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = weightInput,
                        onValueChange = { weightInput = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("MASS (G)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCalibrate(weightInput.toFloatOrNull() ?: 0f)
                    showDialog = false
                }) { Text("CALIBRATE") }
            }
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onTare, modifier = Modifier.weight(1f)) {
            Text("TARE")
        }
        Button(onClick = { showDialog = true }, modifier = Modifier.weight(1f)) {
            Text("CALIBRATE")
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}
