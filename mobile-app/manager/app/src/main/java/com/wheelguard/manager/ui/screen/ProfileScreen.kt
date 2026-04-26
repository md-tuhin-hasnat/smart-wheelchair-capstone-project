package com.wheelguard.manager.ui.screen

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wheelguard.manager.R
import com.wheelguard.manager.data.model.PatientProfile
import com.wheelguard.manager.ui.component.ClinicalCard
import com.wheelguard.manager.ui.viewmodel.ProfileUiState
import com.wheelguard.manager.ui.viewmodel.ProfileViewModel
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var isEditing by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.uiEvent) {
        viewModel.uiEvent.collectLatest { event ->
            when (event) {
                is ProfileViewModel.UiEvent.SaveSuccess -> {
                    snackbarHostState.showSnackbar("Clinical Record Updated")
                    isEditing = false
                }
                is ProfileViewModel.UiEvent.SaveError -> {
                    snackbarHostState.showSnackbar("System Error: ${event.message}")
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "PATIENT RECORD",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                navigationIcon = {
                    if (isEditing) {
                        IconButton(onClick = { isEditing = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                actions = {
                    if (isEditing) {
                        IconButton(onClick = { viewModel.saveProfile() }) {
                            Icon(Icons.Filled.Check, contentDescription = "Save", tint = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        IconButton(onClick = { isEditing = true }) {
                            Icon(Icons.Filled.EditNote, contentDescription = "Edit Note")
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Crossfade(
            targetState = isEditing,
            label = "profile_mode_transition",
            modifier = modifier.padding(innerPadding)
        ) { editing ->
            if (editing) {
                ProfileEditContent(
                    uiState = uiState,
                    onProfileChange = viewModel::updateProfile
                )
            } else {
                ProfileViewContent(profile = uiState.profile)
            }
        }
    }
}

@Composable
private fun ProfileViewContent(profile: PatientProfile) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // ── Patient Identity Header ──────────────────────────────────────────
        PatientIdentityHeader(profile)

        // ── Clinical History ─────────────────────────────────────────────────
        ClinicalCard(
            title = "Clinical Details",
            iconRes = R.mipmap.ic_launcher_foreground,
            accentColor = MaterialTheme.colorScheme.primary
        ) {
            InfoRow(Icons.Filled.History, "Medical Conditions", profile.medicalConditions)
            InfoRow(Icons.Filled.Warning, "Known Allergies", profile.allergies, color = MaterialTheme.colorScheme.error)
            InfoRow(Icons.Filled.Medication, "Recent Medications", profile.currentMedications)
        }

        // ── Emergency Protocols ──────────────────────────────────────────────
        ClinicalCard(
            title = "Emergency Protocol",
            iconRes = R.drawable.ic_medical_fall,
            accentColor = MaterialTheme.colorScheme.error
        ) {
            InfoRow(Icons.Filled.ContactPhone, "Primary Contact", profile.emergencyContactName)
            InfoRow(Icons.Filled.FamilyRestroom, "Relationship", profile.emergencyRelationship)
            InfoRow(Icons.Filled.Phone, "Emergency Phone", profile.emergencyPhone)
            if (profile.secondaryEmergencyPhone.isNotBlank()) {
                InfoRow(Icons.Filled.Phone, "Secondary Phone", profile.secondaryEmergencyPhone)
            }
        }

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun PatientIdentityHeader(profile: PatientProfile) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profile.fullName.takeIf { it.isNotBlank() }?.first()?.uppercase() ?: "?",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Column {
            Text(
                text = profile.fullName.ifBlank { "Unknown Patient" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = profile.bloodGroup.ifBlank { "N/A" },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    text = if (profile.age > 0) "${profile.age} years" else "Age Unset",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value.ifBlank { "Unreported" },
                style = MaterialTheme.typography.bodyMedium,
                color = color,
                fontWeight = if (value.isNotBlank()) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun ProfileEditContent(
    uiState: ProfileUiState,
    onProfileChange: (PatientProfile) -> Unit
) {
    val profile = uiState.profile
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ClinicalCard(title = "RECORD IDENTITY", iconRes = R.mipmap.ic_launcher_foreground) {
            ClinicalTextField(
                value = profile.fullName,
                onValueChange = { onProfileChange(profile.copy(fullName = it)) },
                label = "Legal Full Name"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClinicalTextField(
                    value = if (profile.age > 0) profile.age.toString() else "",
                    onValueChange = { onProfileChange(profile.copy(age = it.toIntOrNull() ?: 0)) },
                    label = "Age",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                ClinicalTextField(
                    value = profile.bloodGroup,
                    onValueChange = { onProfileChange(profile.copy(bloodGroup = it)) },
                    label = "Blood Group",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        ClinicalCard(title = "DIAGNOSTICS & ALERTS") {
            ClinicalTextField(
                value = profile.medicalConditions,
                onValueChange = { onProfileChange(profile.copy(medicalConditions = it)) },
                label = "Existing Conditions",
                minLines = 2
            )
            ClinicalTextField(
                value = profile.allergies,
                onValueChange = { onProfileChange(profile.copy(allergies = it)) },
                label = "Known Allergies"
            )
        }

        ClinicalCard(title = "CONTINGENCY CONTACT", accentColor = MaterialTheme.colorScheme.error) {
            ClinicalTextField(
                value = profile.emergencyContactName,
                onValueChange = { onProfileChange(profile.copy(emergencyContactName = it)) },
                label = "Contact Name"
            )
            ClinicalTextField(
                value = profile.emergencyPhone,
                onValueChange = { onProfileChange(profile.copy(emergencyPhone = it)) },
                label = "Crisis Phone 1",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
        }

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ClinicalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label.uppercase(), style = MaterialTheme.typography.labelSmall) },
        modifier = modifier.fillMaxWidth(),
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant
        ),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    )
}
