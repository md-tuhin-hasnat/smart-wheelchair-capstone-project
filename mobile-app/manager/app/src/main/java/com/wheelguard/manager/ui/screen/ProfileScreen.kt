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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wheelguard.manager.data.model.PatientProfile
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
                    snackbarHostState.showSnackbar("Profile saved successfully")
                    isEditing = false
                }
                is ProfileViewModel.UiEvent.SaveError -> {
                    snackbarHostState.showSnackbar("Error: ${event.message}")
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isEditing) "Edit Profile" else "Patient Profile",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (isEditing) {
                        IconButton(onClick = { isEditing = false }) {
                            Icon(Icons.Filled.Close, "Cancel", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                actions = {
                    if (isEditing) {
                        FilledTonalButton(
                            onClick = { viewModel.saveProfile() },
                            modifier = Modifier.padding(end = 12.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { isEditing = true },
                            modifier = Modifier.padding(end = 12.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit", fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Crossfade(
            targetState = isEditing,
            label = "profile_mode",
            modifier = modifier.padding(innerPadding)
        ) { editing ->
            if (editing) {
                ProfileEditContent(uiState = uiState, onProfileChange = viewModel::updateProfile)
            } else {
                ProfileViewContent(profile = uiState.profile)
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
//  VIEW MODE
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun ProfileViewContent(profile: PatientProfile) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        // ── Identity Header ──
        PatientHeader(profile)

        // ── Medical Info ──
        ProfileSection("Medical Information", Icons.Outlined.MedicalInformation) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    DetailRow(Icons.Outlined.HealthAndSafety, "Medical Conditions", profile.medicalConditions)
                    DetailDivider()
                    DetailRow(Icons.Outlined.Warning, "Allergies", profile.allergies, valueColor = MaterialTheme.colorScheme.error)
                    DetailDivider()
                    DetailRow(Icons.Outlined.Medication, "Medications", profile.currentMedications)
                }
            }
        }

        // ── Emergency Contacts ──
        ProfileSection("Emergency Contacts", Icons.Outlined.ContactPhone) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    DetailRow(Icons.Outlined.Person, "Primary Contact", profile.emergencyContactName)
                    DetailDivider()
                    DetailRow(Icons.Outlined.FamilyRestroom, "Relationship", profile.emergencyRelationship)
                    DetailDivider()
                    DetailRow(Icons.Outlined.Phone, "Phone", profile.emergencyPhone)
                    if (profile.secondaryEmergencyPhone.isNotBlank()) {
                        DetailDivider()
                        DetailRow(Icons.Outlined.PhoneForwarded, "Secondary Phone", profile.secondaryEmergencyPhone)
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun PatientHeader(profile: PatientProfile) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier.size(64.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    profile.fullName.takeIf { it.isNotBlank() }?.first()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    profile.fullName.ifBlank { "Unknown Patient" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (profile.bloodGroup.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)
                        ) {
                            Text(
                                profile.bloodGroup,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        if (profile.age > 0) "${profile.age} years" else "Age not set",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), modifier = Modifier.size(20.dp).padding(top = 2.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(
                value.ifBlank { "Not specified" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (value.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                color = if (value.isNotBlank()) valueColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun DetailDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

// ═════════════════════════════════════════════════════════════════════════════
//  EDIT MODE
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun ProfileEditContent(uiState: ProfileUiState, onProfileChange: (PatientProfile) -> Unit) {
    val profile = uiState.profile
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        ProfileSection("Identity", Icons.Outlined.Badge) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileField(
                        value = profile.fullName,
                        onValueChange = { onProfileChange(profile.copy(fullName = it)) },
                        label = "Full Name"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ProfileField(
                            value = if (profile.age > 0) profile.age.toString() else "",
                            onValueChange = { onProfileChange(profile.copy(age = it.toIntOrNull() ?: 0)) },
                            label = "Age",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        ProfileField(
                            value = profile.bloodGroup,
                            onValueChange = { onProfileChange(profile.copy(bloodGroup = it)) },
                            label = "Blood Group",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        ProfileSection("Medical History", Icons.Outlined.MedicalInformation) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileField(
                        value = profile.medicalConditions,
                        onValueChange = { onProfileChange(profile.copy(medicalConditions = it)) },
                        label = "Medical Conditions",
                        minLines = 2
                    )
                    ProfileField(
                        value = profile.allergies,
                        onValueChange = { onProfileChange(profile.copy(allergies = it)) },
                        label = "Allergies"
                    )
                    ProfileField(
                        value = profile.currentMedications,
                        onValueChange = { onProfileChange(profile.copy(currentMedications = it)) },
                        label = "Current Medications"
                    )
                }
            }
        }

        ProfileSection("Emergency Contact", Icons.Outlined.ContactPhone) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileField(
                        value = profile.emergencyContactName,
                        onValueChange = { onProfileChange(profile.copy(emergencyContactName = it)) },
                        label = "Contact Name"
                    )
                    ProfileField(
                        value = profile.emergencyRelationship,
                        onValueChange = { onProfileChange(profile.copy(emergencyRelationship = it)) },
                        label = "Relationship"
                    )
                    ProfileField(
                        value = profile.emergencyPhone,
                        onValueChange = { onProfileChange(profile.copy(emergencyPhone = it)) },
                        label = "Phone Number",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                    ProfileField(
                        value = profile.secondaryEmergencyPhone,
                        onValueChange = { onProfileChange(profile.copy(secondaryEmergencyPhone = it)) },
                        label = "Secondary Phone (optional)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                }
            }
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun ProfileField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(12.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    )
}

// ─── Shared ──────────────────────────────────────────────────────────────────

@Composable
private fun ProfileSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 4.dp)
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        content()
    }
}
