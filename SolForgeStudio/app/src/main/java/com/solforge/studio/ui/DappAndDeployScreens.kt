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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solforge.studio.network.EvmNetworks
import com.solforge.studio.web3.DappWeb3View

@Composable
fun DappStudioScreen(
    ui: StudioUiState,
    viewModel: SolForgeStudioViewModel,
    context: Context
) {
    var selectedDappFileIdx by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("AI dApp Studio & Live Preview", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Generates a complete interactive Web3 frontend bound to your active contract ABI and runs live inside an EIP-1193 wallet-connected preview.",
            color = TextMuted,
            fontSize = 11.sp
        )

        if (!ui.auth.isSignedIn) {
            GoogleSignInGateCard(
                featureName = "AI dApp Builder",
                busy = ui.auth.busy,
                error = ui.auth.error,
                onSignInClick = { viewModel.signInWithGoogle(context) }
            )
        }

        OutlinedTextField(
            value = ui.dappPrompt,
            onValueChange = { viewModel.updateDappPrompt(it, ui.dappTheme, ui.dappArchetype) },
            label = { Text("Describe your dApp Interface & Controls") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("auto" to "Auto UI", "defi" to "DeFi", "token" to "Token", "nft" to "NFT").forEach { (id, lbl) ->
                FilterChip(
                    selected = ui.dappArchetype == id,
                    onClick = { viewModel.updateDappPrompt(ui.dappPrompt, ui.dappTheme, id) },
                    label = { Text(lbl, fontSize = 11.sp) }
                )
            }
        }

        Button(
            onClick = { viewModel.generateDappWithAi() },
            enabled = !ui.generatingDapp && ui.auth.isSignedIn,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Web, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (ui.generatingDapp) (ui.dappStatus ?: "Building dApp...") else "Generate dApp with AI")
        }

        if (!ui.dappError.isNullOrBlank()) {
            Text(ui.dappError, color = RedErr, fontSize = 12.sp)
        }

        ui.generatedDapp?.let { dapp ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(dapp.dappTitle, color = GreenOk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(dapp.summary, color = TextMuted, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = ui.showDappLivePreview,
                        onClick = { viewModel.toggleDappPreview(true) },
                        label = { Text("Live Preview", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = !ui.showDappLivePreview,
                        onClick = { viewModel.toggleDappPreview(false) },
                        label = { Text("Code (${dapp.files.size})", fontSize = 10.sp) }
                    )
                }
            }

            if (ui.showDappLivePreview) {
                DappWeb3View(
                    walletAddress = ui.wallet?.address,
                    unlockedPrivateKey = ui.unlockedPrivateKey,
                    networkId = ui.selectedNetworkId,
                    htmlContent = dapp.previewHtml,
                    heightDp = 380,
                    onRequestBiometricSign = { _, onApproved -> viewModel.requestBiometricGate(onApproved) }
                )
            } else if (dapp.files.isNotEmpty()) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dapp.files.forEachIndexed { idx, f ->
                        FilterChip(
                            selected = selectedDappFileIdx == idx,
                            onClick = { selectedDappFileIdx = idx },
                            label = { Text(f.path, fontSize = 10.sp) }
                        )
                    }
                }
                val file = dapp.files.getOrElse(selectedDappFileIdx) { dapp.files.first() }
                Text(
                    file.content,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PanelBg)
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
fun DeployScreen(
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
        Text("Deploy Contract & AI Gas Optimizer", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)

        // Network Selection
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EvmNetworks.all.forEach { net ->
                FilterChip(
                    selected = ui.selectedNetworkId == net.id,
                    onClick = { viewModel.selectNetwork(net.id) },
                    label = { Text(net.shortName, fontSize = 11.sp) }
                )
            }
        }

        // Simulation vs Live Signing Mode
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = ui.deployModeSimulated,
                onClick = { viewModel.setDeploySimulated(true) },
                label = { Text("Simulated EVM Sandbox", fontSize = 11.sp) }
            )
            FilterChip(
                selected = !ui.deployModeSimulated,
                onClick = { viewModel.setDeploySimulated(false) },
                label = { Text("Live RPC Wallet Sign", fontSize = 11.sp) }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.deployCompiledContract() },
                enabled = !ui.deploying,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (ui.deploying) "Deploying..." else "Deploy", fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = { viewModel.optimizeGasWithAi() },
                enabled = !ui.optimizingGas && ui.auth.isSignedIn,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (ui.optimizingGas) "Analyzing..." else "AI Optimize Gas", fontSize = 12.sp)
            }
        }

        if (!ui.auth.isSignedIn) {
            GoogleSignInGateCard(
                featureName = "AI Gas Optimizer",
                busy = ui.auth.busy,
                error = ui.auth.error,
                onSignInClick = { viewModel.signInWithGoogle(context) }
            )
        }

        if (!ui.deployError.isNullOrBlank()) {
            Text(ui.deployError, color = RedErr, fontSize = 12.sp)
        }

        ui.gasReport?.let { rep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardBg)
                    .border(1.dp, AmberWarn.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("AI Gas Audit · Est. Savings ${rep.estimatedSavingsPercent}", color = AmberWarn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(rep.summary, color = TextPrimary, fontSize = 12.sp)
                rep.tips.forEach { t ->
                    Text("• ${t.title} (${t.estimatedSavingsGas}): ${t.explanation}", color = TextMuted, fontSize = 11.sp)
                }
                if (rep.hasCodeChanges) {
                    Button(onClick = { viewModel.applyGasOptimization() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Apply Optimized Code & Recompile")
                    }
                }
            }
        }

        // Deployed Contracts Log
        if (ui.deployments.isNotEmpty()) {
            Text("Deployed Contracts (${ui.deployments.size})", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            ui.deployments.forEach { dep ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelBg)
                        .border(1.dp, GreenOk.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${dep.contractName} on ${dep.networkName}", color = GreenOk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Contract: ${dep.address}", color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("TxHash: ${dep.txHash.take(28)}...", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
