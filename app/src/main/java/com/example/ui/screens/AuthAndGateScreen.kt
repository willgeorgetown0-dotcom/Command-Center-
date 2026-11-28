package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.model.CommandConstants
import com.example.ui.AccessGateState
import com.example.ui.CommandUiState
import com.example.ui.components.CommandTopHeader
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.components.TacticalDropdown
import com.example.ui.components.TacticalTextField
import com.example.ui.theme.CommandAmber
import com.example.ui.theme.CommandGold
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.EmergencyRedSoft
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBackground

@Composable
fun GoogleSignInGateScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TacticalCard(borderColor = CommandGold.copy(alpha = 0.35f)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(CommandGold, CommandAmber))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = stringResource(R.string.cd_shield_logo),
                            tint = Color.Black,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.command_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.command_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        color = EmergencyRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmergencyRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = EmergencyRedSoft,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "LOCKED — Sign in with Google to access Operator Profile, Command Wall, Live CCTV & Map.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFF8A80),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            isLoading = true
                            authError = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    authError = msg
                                },
                                onAuthCancelled = {
                                    isLoading = false
                                },
                            )
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CommandGold,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(13.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("google_sign_in_button"),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.Black,
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.sign_in_google).uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }

                    if (!authError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = authError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmergencyRedSoft,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OperatorAccessGateScreen(
    uiState: CommandUiState,
    userEmail: String?,
    onShieldTap: () -> Unit,
    onVerifyCommanderPin: (String) -> Unit,
    onRegister: (name: String, phone: String, nin: String, zone: String, role: String) -> Unit,
    onVerifyCode: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var nin by remember { mutableStateOf("") }
    var zone by remember { mutableStateOf("Bamunanika") }
    var role by remember { mutableStateOf("Guard") }
    var activationCode by remember { mutableStateOf("") }
    var commanderPin by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBackground)
            .navigationBarsPadding(),
    ) {
        CommandTopHeader(
            operatorLabel = userEmail ?: "AUTHENTICATED",
            isLiveCloud = true,
            onShieldTap = onShieldTap,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val gate = uiState.accessGate) {
                AccessGateState.Loading -> {
                    TacticalCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = CommandGold,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Syncing operator clearance from Firestore...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                is AccessGateState.PendingApproval -> {
                    TacticalCard(borderColor = CommandGold.copy(alpha = 0.5f)) {
                        SectionHeader(
                            title = "CLEARANCE PENDING",
                            icon = Icons.Filled.Lock,
                            accentColor = CommandGold,
                            trailing = {
                                StatusPill(
                                    text = "PENDING",
                                    containerColor = CommandGold.copy(alpha = 0.16f),
                                    contentColor = CommandGold,
                                )
                            },
                        )
                        Text(
                            text = "${gate.profile.name} (${gate.profile.role} • ${gate.profile.zone}) is awaiting Commander approval. Your Command Wall, CCTV, and Live Map unlock automatically once approved.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }

                    TacticalCard(borderColor = RadarCyan.copy(alpha = 0.4f)) {
                        SectionHeader(
                            title = "ACTIVATION CODE",
                            icon = Icons.Filled.Key,
                            accentColor = RadarCyan,
                        )
                        TacticalTextField(
                            value = activationCode,
                            onValueChange = { activationCode = it.uppercase() },
                            label = "Issued Code",
                            placeholder = "BAMA-XXXX-XXXX",
                            testTag = "activation_code_input",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onVerifyCode(activationCode) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RadarCyan,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("activate_code_button"),
                        ) {
                            Text("VERIFY ACTIVATION", fontWeight = FontWeight.Black)
                        }
                    }
                }

                is AccessGateState.Rejected -> {
                    TacticalCard(borderColor = EmergencyRed.copy(alpha = 0.5f)) {
                        SectionHeader(
                            title = "ACCESS REVOKED / REJECTED",
                            icon = Icons.Filled.Lock,
                            accentColor = EmergencyRedSoft,
                        )
                        Text(
                            text = "Reason: ${gate.profile.rejectionReason.ifBlank { "Contact Commander" }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                    }
                }

                AccessGateState.NeedsRegistration -> {
                    TacticalCard {
                        SectionHeader(
                            title = "REGISTER — REQUEST ACCESS",
                            icon = Icons.Filled.Badge,
                            accentColor = CommandGold,
                        )
                        TacticalTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = "Full Name *",
                            placeholder = "John Kato",
                            testTag = "register_name_input",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TacticalTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = "Phone *",
                                placeholder = "0759482885",
                                modifier = Modifier.weight(1f),
                                testTag = "register_phone_input",
                            )
                            TacticalTextField(
                                value = nin,
                                onValueChange = { nin = it.uppercase() },
                                label = "NIN *",
                                placeholder = "CMxxxxxxxx",
                                modifier = Modifier.weight(1f),
                                testTag = "register_nin_input",
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TacticalDropdown(
                                label = "Zone *",
                                selected = zone,
                                options = CommandConstants.ZONES,
                                onSelected = { zone = it },
                                modifier = Modifier.weight(1f),
                                testTag = "register_zone_dropdown",
                            )
                            TacticalDropdown(
                                label = "Role *",
                                selected = role,
                                options = CommandConstants.ROLES,
                                onSelected = { role = it },
                                modifier = Modifier.weight(1f),
                                testTag = "register_role_dropdown",
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { onRegister(fullName, phone, nin, zone, role) },
                            enabled = !uiState.isSubmitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CommandGold,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(13.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("submit_registration_button"),
                        ) {
                            Text(
                                text = if (uiState.isSubmitting) "SUBMITTING..." else "SUBMIT FOR APPROVAL",
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }

                is AccessGateState.Approved -> Unit
            }

            // Secret 5-tap Shield Commander Console Gate
            AnimatedVisibility(visible = uiState.secretCommanderBoxOpen) {
                TacticalCard(borderColor = EmergencyRed.copy(alpha = 0.6f)) {
                    SectionHeader(
                        title = "COMMANDER CONSOLE",
                        icon = Icons.Filled.AdminPanelSettings,
                        accentColor = EmergencyRedSoft,
                    )
                    TacticalTextField(
                        value = commanderPin,
                        onValueChange = { commanderPin = it },
                        label = "Master PIN",
                        placeholder = "••••",
                        visualTransformation = PasswordVisualTransformation(),
                        testTag = "commander_pin_input",
                    )
                    if (uiState.commanderLockoutSecondsLeft > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "LOCKED — Try again in ${uiState.commanderLockoutSecondsLeft}s",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmergencyRedSoft,
                        )
                    } else if (uiState.commanderPinAttempts > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Wrong PIN — Attempt ${uiState.commanderPinAttempts}/3",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmergencyRedSoft,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onVerifyCommanderPin(commanderPin) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmergencyRed,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_commander_console_button"),
                    ) {
                        Text("OPEN CONSOLE", fontWeight = FontWeight.Black)
                    }
                }
            }

            if (!uiState.statusMessage.isNullOrBlank()) {
                Surface(
                    color = LiveGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = LiveGreen)
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = LiveGreen,
                        )
                    }
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmergencyRedSoft,
                )
            }

            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("gate_sign_out_button"),
            ) {
                Text("SWITCH GOOGLE ACCOUNT / SIGN OUT", color = TextPrimary)
            }
        }
    }
}
