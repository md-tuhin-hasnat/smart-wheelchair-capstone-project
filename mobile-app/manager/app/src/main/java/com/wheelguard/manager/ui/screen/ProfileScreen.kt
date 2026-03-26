package com.wheelguard.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wheelguard.manager.data.model.PatientProfile
import com.wheelguard.manager.ui.theme.WheelGuardColors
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

    LaunchedEffect(viewModel.uiEvent) {
        viewModel.uiEvent.collectLatest { event ->
            when (event) {
                is ProfileViewModel.UiEvent.SaveSuccess -> {
                    snackbarHostState.showSnackbar("Profile saved successfully")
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
                        "Patient Profile",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        ProfileContent(
            uiState = uiState,
            onProfileChange = viewModel::updateProfile,
            onSave = viewModel::saveProfile,
            modifier = modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun ProfileContent(
    uiState: ProfileUiState,
    onProfileChange: (PatientProfile) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = uiState.profile

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Personal Information
        ProfileSectionCard(title = "Personal Information") {
            WheelGuardTextField(
                value = profile.fullName,
                onValueChange = { onProfileChange(profile.copy(fullName = it)) },
                label = "Full Name",
                icon = Icons.Filled.Person
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                WheelGuardTextField(
                    value = if (profile.age > 0) profile.age.toString() else "",
                    onValueChange = { onProfileChange(profile.copy(age = it.toIntOrNull() ?: 0)) },
                    label = "Age",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    icon = Icons.Filled.CalendarToday,
                    modifier = Modifier.weight(1f)
                )
                WheelGuardTextField(
                    value = profile.bloodGroup,
                    onValueChange = { onProfileChange(profile.copy(bloodGroup = it)) },
                    label = "Blood Type",
                    icon = Icons.Filled.Bloodtype,
                    modifier = Modifier.weight(1f)
                )
            }
            WheelGuardTextField(
                value = profile.address,
                onValueChange = { onProfileChange(profile.copy(address = it)) },
                label = "Address",
                singleLine = false,
                minLines = 2,
                icon = Icons.Filled.Home
            )
        }

        // Health Condition
        ProfileSectionCard(title = "Health Condition") {
            WheelGuardTextField(
                value = profile.medicalConditions,
                onValueChange = { onProfileChange(profile.copy(medicalConditions = it)) },
                label = "Medical Conditions (e.g., Asthma, Diabetes)",
                singleLine = false,
                minLines = 2,
                icon = Icons.Filled.MedicalServices
            )
            WheelGuardTextField(
                value = profile.allergies,
                onValueChange = { onProfileChange(profile.copy(allergies = it)) },
                label = "Allergies",
                singleLine = false,
                icon = Icons.Filled.Warning
            )
            WheelGuardTextField(
                value = profile.currentMedications,
                onValueChange = { onProfileChange(profile.copy(currentMedications = it)) },
                label = "Current Medications",
                singleLine = false,
                minLines = 2,
                icon = Icons.Filled.Medication
            )
        }

        // Emergency Contact
        ProfileSectionCard(title = "Emergency Contacts") {
            WheelGuardTextField(
                value = profile.emergencyContactName,
                onValueChange = { onProfileChange(profile.copy(emergencyContactName = it)) },
                label = "Primary Contact Name",
                icon = Icons.Filled.ContactPhone
            )
            WheelGuardTextField(
                value = profile.emergencyRelationship,
                onValueChange = { onProfileChange(profile.copy(emergencyRelationship = it)) },
                label = "Relationship (e.g., Spouse, Child)",
                icon = Icons.Filled.FamilyRestroom
            )
            WheelGuardTextField(
                value = profile.emergencyPhone,
                onValueChange = { onProfileChange(profile.copy(emergencyPhone = it)) },
                label = "Primary Phone Number",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                icon = Icons.Filled.Phone
            )
            WheelGuardTextField(
                value = profile.secondaryEmergencyPhone,
                onValueChange = { onProfileChange(profile.copy(secondaryEmergencyPhone = it)) },
                label = "Secondary Phone (Optional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                icon = Icons.Filled.Phone
            )
        }

        Button(
            onClick = onSave,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
                .height(56.dp),
            enabled = !uiState.isSaving,
            shape = RoundedCornerShape(9999.dp), // Pill shape
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    "Save Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun ProfileSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun WheelGuardTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        leadingIcon = icon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
        ),
        shape = RoundedCornerShape(8.dp)
    )
}
