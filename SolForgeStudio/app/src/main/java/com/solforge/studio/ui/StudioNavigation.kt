package com.solforge.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solforge.studio.ai.AiCatalog

val DarkBg = Color(0xFF0B0D10)
val PanelBg = Color(0xFF111419)
val CardBg = Color(0xFF161A21)
val PrimaryBlue = Color(0xFF3B82F6)
val SoftBlue = Color(0xFF60A5FA)
val GreenOk = Color(0xFF4ADE80)
val AmberWarn = Color(0xFFFBBF24)
val RedErr = Color(0xFFF87171)
val TextPrimary = Color(0xFFE8ECF1)
val TextMuted = Color(0xFF9AA4B2)

@Composable
fun SolForgeTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = PrimaryBlue,
        background = DarkBg,
        surface = PanelBg,
        surfaceVariant = CardBg,
        onPrimary = Color.White,
        onBackground = TextPrimary,
        onSurface = TextPrimary,
        error = RedErr
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun SolForgeStudioApp(viewModel: SolForgeStudioViewModel) {
    val ui by viewModel.ui.collectAsState()
    val context = LocalContext.current
    var showSettingsDialog by remember { mutableStateOf(false) }
    var audioBrowserInitialized by rememberSaveable {
        mutableStateOf(ui.activeTab == StudioTab.AUDIO)
    }

    LaunchedEffect(ui.activeTab) {
        if (ui.activeTab == StudioTab.AUDIO) audioBrowserInitialized = true
    }

    SolForgeTheme {
        Box(modifier = Modifier.fillMaxSize().background(DarkBg)) {
            Scaffold(
                containerColor = DarkBg,
                topBar = {
                    StudioTopBar(
                        ui = ui,
                        onSignInClick = { viewModel.signInWithGoogle(context) },
                        onSignOutClick = { viewModel.signOutGoogle() },
                        onCloudSaveClick = { viewModel.saveActiveProjectToCloud() },
                        onOpenSettings = { showSettingsDialog = true }
                    )
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = PanelBg,
                        tonalElevation = 0.dp
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = ui.activeTab == tab
                            val icon = when (tab) {
                                StudioTab.WORKSPACE -> Icons.Default.Code
                                StudioTab.GENERATE -> Icons.Default.AutoAwesome
                                StudioTab.DAPP -> Icons.Default.Web
                                StudioTab.DEPLOY -> Icons.Default.RocketLaunch
                                StudioTab.WALLET -> Icons.Default.AccountBalanceWallet
                                StudioTab.GOOGLE_AI -> Icons.Default.AutoAwesome
                                StudioTab.AUDIO -> Icons.Default.Headphones
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = tab.label, modifier = Modifier.size(20.dp)) },
                                label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SoftBlue,
                                    selectedTextColor = TextPrimary,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = PrimaryBlue.copy(alpha = 0.18f)
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (audioBrowserInitialized) {
                        AudioBrowserScreen(visible = ui.activeTab == StudioTab.AUDIO)
                    }
                    when (ui.activeTab) {
                        StudioTab.WORKSPACE -> WorkspaceScreen(ui, viewModel, context)
                        StudioTab.GENERATE -> GenerateScreen(ui, viewModel, context)
                        StudioTab.DAPP -> DappStudioScreen(ui, viewModel, context)
                        StudioTab.DEPLOY -> DeployScreen(ui, viewModel, context)
                        StudioTab.WALLET -> WalletScreen(ui, viewModel, context)
                        StudioTab.GOOGLE_AI -> GoogleAiStudioScreen(ui, viewModel, context)
                        StudioTab.AUDIO -> Unit
                    }
                }
            }

            if (showSettingsDialog) {
                StudioSettingsDialog(
                    ui = ui,
                    onSave = { url, provider, model, orKey ->
                        viewModel.updateApiBaseUrl(url)
                        viewModel.updateAiConfig(provider, model, orKey)
                        showSettingsDialog = false
                    },
                    onDismiss = { showSettingsDialog = false }
                )
            }

            // Capture / Background Privacy Veil
            if (ui.shield.shouldMaskSecretsOverlay) {
                PrivacyVeilOverlay(externalDisplay = ui.shield.externalDisplayMirroring)
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    ui: StudioUiState,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onCloudSaveClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(PrimaryBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "SolForge Studio",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = GreenOk, modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (ui.auth.isSignedIn) "AI Studio Unlocked · ${ui.aiConfig.model}"
                            else "Sign in to unlock AI Studio",
                            color = if (ui.auth.isSignedIn) GreenOk else AmberWarn,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (ui.auth.isSignedIn) {
                    IconButton(onClick = onCloudSaveClick, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.CloudDone,
                            contentDescription = "Save to Firestore",
                            tint = if (ui.cloudSyncing) AmberWarn else GreenOk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    TextButton(
                        onClick = onSignOutClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            ui.auth.displayName?.split(" ")?.firstOrNull() ?: "Account",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Button(
                        onClick = onSignInClick,
                        enabled = !ui.auth.busy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (ui.auth.busy) "Signing..." else "Google Sign-In", fontSize = 11.sp)
                    }
                }

                IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = "AI Model & Backend Settings", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun GoogleSignInGateCard(
    featureName: String,
    busy: Boolean,
    error: String?,
    onSignInClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF141D2B))
            .border(1.dp, PrimaryBlue.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Google Sign-In Required for $featureName", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Sign in with your Google account inside SolForge Android to unlock AI Studio code generation, auto-debugging, dApp creation, gas optimization, and Firestore sync.",
            color = TextMuted,
            fontSize = 11.sp
        )
        if (!error.isNullOrBlank()) {
            Text(error, color = RedErr, fontSize = 11.sp)
        }
        Button(onClick = onSignInClick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (busy) "Connecting Google Account..." else "Sign in with Google to Unlock AI Studio")
        }
    }
}

@Composable
private fun StudioSettingsDialog(
    ui: StudioUiState,
    onSave: (url: String, provider: String, model: String, openRouterKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    var urlInput by remember { mutableStateOf(ui.apiBaseUrl) }
    var provider by remember { mutableStateOf(ui.aiConfig.provider) }
    var model by remember { mutableStateOf(ui.aiConfig.model) }
    var openRouterKey by remember { mutableStateOf(ui.aiConfig.openRouterApiKey) }

    val models = if (provider == "google") AiCatalog.googleModels else AiCatalog.openRouterFreeModels

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelBg,
        title = { Text("AI Studio & Backend Configuration", color = TextPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("AI Provider", color = TextMuted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = provider == "google",
                        onClick = {
                            provider = "google"
                            model = AiCatalog.googleModels.first().id
                        },
                        label = { Text("Google Gemini", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = provider == "openrouter",
                        onClick = {
                            provider = "openrouter"
                            model = AiCatalog.openRouterFreeModels.first().id
                        },
                        label = { Text("OpenRouter Free", fontSize = 11.sp) }
                    )
                }

                Text("Active Model", color = TextMuted, fontSize = 11.sp)
                models.forEach { preset ->
                    FilterChip(
                        selected = model == preset.id,
                        onClick = { model = preset.id },
                        label = { Text(preset.label, fontSize = 11.sp) }
                    )
                }

                if (provider == "openrouter") {
                    OutlinedTextField(
                        value = openRouterKey,
                        onValueChange = { openRouterKey = it },
                        label = { Text("OpenRouter API Key (optional)", fontSize = 11.sp) },
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("SolForge Backend URL", fontSize = 11.sp) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(urlInput, provider, model, openRouterKey) }) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PrivacyVeilOverlay(externalDisplay: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090C)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(Icons.Default.Security, contentDescription = null, tint = GreenOk, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(12.dp))
            Text("SolForge Shield Active", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                if (externalDisplay) "Unsecured external display or screen cast detected. Wallet secrets are masked."
                else "App backgrounded — workspace and keys are veiled from OS task switcher.",
                color = TextMuted,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
