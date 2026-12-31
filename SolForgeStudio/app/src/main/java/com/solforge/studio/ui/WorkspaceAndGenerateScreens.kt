package com.solforge.studio.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WorkspaceScreen(
    ui: StudioUiState,
    viewModel: SolForgeStudioViewModel,
    context: Context
) {
    val activeProj = ui.activeProject
    val activeFile = ui.activeFile

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!ui.lastCloudSyncNote.isNullOrBlank()) {
            Text(ui.lastCloudSyncNote, color = GreenOk, fontSize = 11.sp)
        }

        // Project Selector
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ui.projects.forEach { proj ->
                FilterChip(
                    selected = proj.id == activeProj.id,
                    onClick = { viewModel.selectProject(proj.id) },
                    label = { Text(proj.name, fontSize = 11.sp) }
                )
            }
        }

        // File Tabs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            activeProj.files.forEach { file ->
                FilterChip(
                    selected = file.id == activeFile.id,
                    onClick = { viewModel.selectFile(file.id) },
                    label = { Text(file.path.substringAfterLast('/'), fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                )
            }
        }

        // Code Editor Card
        OutlinedTextField(
            value = activeFile.content,
            onValueChange = { viewModel.updateActiveFileContent(it) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 250.dp, max = 380.dp),
            textStyle = LocalTextStyle.current.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = TextPrimary
            ),
            label = { Text(activeFile.path, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        )

        // Compile + AI Auto-Debug Buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.compileActiveProject() },
                enabled = !ui.compiling,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (ui.compiling) "Compiling..." else "Compile Solc", fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = { viewModel.runAiDebugOnActiveFile() },
                enabled = !ui.debugging && ui.auth.isSignedIn,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (ui.debugging) "Auditing..." else "AI Auto-Debug", fontSize = 12.sp)
            }
        }

        if (!ui.auth.isSignedIn) {
            GoogleSignInGateCard(
                featureName = "AI Auto-Debug",
                busy = ui.auth.busy,
                error = ui.auth.error,
                onSignInClick = { viewModel.signInWithGoogle(context) }
            )
        }

        if (!ui.compileError.isNullOrBlank()) {
            Text(ui.compileError, color = RedErr, fontSize = 12.sp)
        }

        // Compiler Output Card
        ui.compileResult?.let { comp ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PanelBg)
                    .border(1.dp, if (comp.ok) GreenOk.copy(alpha = 0.4f) else RedErr.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    if (comp.ok) "Compiled Successfully (${comp.compilerVersion})" else "Compilation Failed",
                    color = if (comp.ok) GreenOk else RedErr,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                comp.contracts.forEach { c ->
                    Text(
                        "• ${c.name} · ${c.bytecodeSizeBytes} bytes · Est. Gas ${c.estimatedDeployGas ?: "N/A"}",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                comp.diagnostics.forEach { d ->
                    Text(
                        "[${d.severity}] ${d.message}",
                        color = if (d.severity == "error") RedErr else AmberWarn,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // AI Debug Report
        if (!ui.debugStatus.isNullOrBlank()) {
            Text(ui.debugStatus, color = SoftBlue, fontSize = 11.sp)
        }
        ui.debugReport?.let { rep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardBg)
                    .border(1.dp, SoftBlue.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("AI Security & Fix Report", color = SoftBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(rep.summary, color = TextPrimary, fontSize = 12.sp)
                rep.issues.forEach { iss ->
                    Text("• [${iss.severity}] ${iss.title}: ${iss.explanation}", color = TextMuted, fontSize = 11.sp)
                }
                if (rep.hasChanges) {
                    Button(onClick = { viewModel.applyDebugFix() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Apply AI Fix & Recompile")
                    }
                }
            }
        }
    }
}

@Composable
fun GenerateScreen(
    ui: StudioUiState,
    viewModel: SolForgeStudioViewModel,
    context: Context
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("AI Studio Full-Stack Project Generator", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Generates multi-file Solidity contracts, deployment scripts, and tests, then compiles & auto-fixes inside your Android Studio Workspace.",
            color = TextMuted,
            fontSize = 11.sp
        )

        if (!ui.auth.isSignedIn) {
            GoogleSignInGateCard(
                featureName = "AI Studio Project Generator",
                busy = ui.auth.busy,
                error = ui.auth.error,
                onSignInClick = { viewModel.signInWithGoogle(context) }
            )
        }

        OutlinedTextField(
            value = ui.generateProjectName,
            onValueChange = { viewModel.updateGenerateFields(ui.generatePrompt, it, ui.generateBackendLang, ui.generateAutoFix) },
            label = { Text("Project Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = ui.generatePrompt,
            onValueChange = { viewModel.updateGenerateFields(it, ui.generateProjectName, ui.generateBackendLang, ui.generateAutoFix) },
            label = { Text("Describe your Web3 Contract & Architecture") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
        )

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("node" to "Node/TS", "python" to "Python", "rust" to "Rust").forEach { (id, lbl) ->
                    FilterChip(
                        selected = ui.generateBackendLang == id,
                        onClick = { viewModel.updateGenerateFields(ui.generatePrompt, ui.generateProjectName, id, ui.generateAutoFix) },
                        label = { Text(lbl, fontSize = 11.sp) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = ui.generateAutoFix,
                    onCheckedChange = { viewModel.updateGenerateFields(ui.generatePrompt, ui.generateProjectName, ui.generateBackendLang, it) }
                )
                Text("Auto-Fix", color = TextPrimary, fontSize = 11.sp)
            }
        }

        Button(
            onClick = { viewModel.generateFullProjectWithAi() },
            enabled = !ui.generatingProject && ui.auth.isSignedIn,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (ui.generatingProject) "AI Studio Generating..." else "Generate & Compile Project")
        }

        if (!ui.generateError.isNullOrBlank()) {
            Text(ui.generateError, color = RedErr, fontSize = 12.sp)
        }

        if (ui.generateStatusLog.isNotEmpty() || ui.generateThoughts.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PanelBg)
                    .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Live AI Studio Stream", color = SoftBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                ui.generateStatusLog.forEach { log ->
                    Text(log, color = GreenOk, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                if (ui.generateThoughts.isNotBlank()) {
                    Text(ui.generateThoughts.takeLast(900), color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
