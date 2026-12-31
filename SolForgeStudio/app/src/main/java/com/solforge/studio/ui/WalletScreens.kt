package com.solforge.studio.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solforge.studio.network.EvmNetworks
import com.solforge.studio.web3.DappWeb3View

@Composable
fun WalletScreen(
    ui: StudioUiState,
    viewModel: SolForgeStudioViewModel,
    context: Context
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Screenshot & Capture Shield Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF102217))
                .border(1.dp, GreenOk.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = GreenOk, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("7-Layer Hardware Screenshot Shield Active", color = GreenOk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "FLAG_SECURE · Recents Blanking · Capture Attempts Blocked: ${ui.shield.screenshotAttemptCount}",
                color = TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            if (ui.shield.clipboardClearCountdownSec > 0) {
                Text(
                    "Clipboard wipes automatically in ${ui.shield.clipboardClearCountdownSec}s",
                    color = AmberWarn,
                    fontSize = 10.sp
                )
            }
        }

        if (!ui.walletError.isNullOrBlank()) {
            Text(ui.walletError, color = RedErr, fontSize = 12.sp)
        }
        if (!ui.walletStatusNote.isNullOrBlank()) {
            Text(ui.walletStatusNote, color = SoftBlue, fontSize = 11.sp)
        }

        val wallet = ui.wallet
        if (wallet == null) {
            WalletSetupCard(ui, viewModel)
        } else {
            WalletOverviewCard(ui, viewModel)
            if (ui.isWalletLocked) {
                WalletUnlockCard(ui, viewModel)
            } else {
                WalletSecurityAndSecretsCard(ui, viewModel)
                WalletTokenImporterCard(ui, viewModel)
                WalletTransferCard(ui, viewModel, context)
            }
            WalletFaucetsCard(ui, context)
            WalletWeb3BrowserCard(ui, viewModel)
            WalletAiInspectorCard(ui, viewModel, context)
        }
    }
}

@Composable
private fun WalletSetupCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Create or Import EVM Wallet", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = ui.createLabelInput,
            onValueChange = { viewModel.updateWalletInputs(createLabel = it) },
            label = { Text("Wallet Label") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(onClick = { viewModel.createNewWallet() }, modifier = Modifier.fillMaxWidth()) {
            Text("Generate New 12-Word BIP-39 Wallet")
        }
        HorizontalDivider(color = Color(0x14FFFFFF))
        OutlinedTextField(
            value = ui.importSecretInput,
            onValueChange = { viewModel.updateWalletInputs(importSecret = it) },
            label = { Text("12/24-Word Seed, 0x Private Key, or JSON Backup") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(onClick = { viewModel.importWallet() }, modifier = Modifier.fillMaxWidth()) {
            Text("Import Existing Wallet")
        }
    }
}

@Composable
private fun WalletOverviewCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel) {
    val wallet = ui.wallet ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(wallet.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(wallet.address, color = SoftBlue, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            IconButton(onClick = { viewModel.copySafe("Address", wallet.address, isSensitive = false) }) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Address", tint = TextMuted)
            }
        }

        ui.qrBitmap?.let { bmp ->
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .padding(8.dp)
            ) {
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "Wallet QR", modifier = Modifier.size(130.dp))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Public Chain Balances", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { viewModel.refreshBalances() }, enabled = !ui.refreshingBalances) {
                Text(if (ui.refreshingBalances) "Refreshing..." else "Refresh RPCs", fontSize = 11.sp)
            }
        }

        ui.balances.forEach { b ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(b.network.name, color = TextMuted, fontSize = 11.sp)
                Text(
                    "${b.balanceFormatted} ${b.network.nativeSymbol} (${b.gasPriceGwei} gwei)",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun WalletUnlockCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CardBg)
            .border(1.dp, AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Vault Locked (AES-256-GCM)", color = AmberWarn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = ui.unlockPassphraseInput,
            onValueChange = { viewModel.updateWalletInputs(unlockPass = it) },
            label = { Text("Enter Vault Passphrase") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(onClick = { viewModel.unlockWallet() }, modifier = Modifier.fillMaxWidth()) {
            Text("Unlock Wallet")
        }
    }
}

@Composable
private fun WalletSecurityAndSecretsCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel) {
    val wallet = ui.wallet ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Biometric Secret Reveal & Vault Lock", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.toggleSecretVisibilityWithBiometric() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (ui.secretsRevealed) "Hide Secrets" else "Biometric Reveal", fontSize = 11.sp)
            }
            if (wallet.encrypted) {
                OutlinedButton(onClick = { viewModel.lockSessionNow() }) {
                    Text("Lock Now", fontSize = 11.sp)
                }
            }
            TextButton(onClick = { viewModel.deleteWallet() }) {
                Text("Wipe", color = RedErr, fontSize = 11.sp)
            }
        }

        if (ui.secretsRevealed) {
            ui.unlockedMnemonic?.let { mn ->
                Text("Mnemonic: $mn", color = AmberWarn, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                TextButton(onClick = { viewModel.copySafe("Mnemonic", mn, isSensitive = true) }) {
                    Text("Copy Seed (Protected Clipboard)", fontSize = 11.sp)
                }
            }
            ui.unlockedPrivateKey?.let { pk ->
                Text("Private Key: $pk", color = AmberWarn, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                TextButton(onClick = { viewModel.copySafe("Private Key", pk, isSensitive = true) }) {
                    Text("Copy Private Key (Protected Clipboard)", fontSize = 11.sp)
                }
            }
        }

        if (!wallet.encrypted) {
            OutlinedTextField(
                value = ui.lockPassphraseInput,
                onValueChange = { viewModel.updateWalletInputs(lockPass = it) },
                label = { Text("Encrypt Vault Passphrase (min 6 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(onClick = { viewModel.lockWalletWithPassphrase() }, modifier = Modifier.fillMaxWidth()) {
                Text("Encrypt & Lock with AES-256-GCM")
            }
        }
    }
}

@Composable
private fun WalletTokenImporterCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("ERC-20 Token Importer", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = ui.tokenAddressInput,
                onValueChange = { viewModel.updateWalletInputs(tokenAddress = it) },
                label = { Text("0x Token Contract Address") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = { viewModel.importTokenByAddress() }, enabled = !ui.importingToken) {
                Text(if (ui.importingToken) "..." else "Import", fontSize = 11.sp)
            }
        }
        ui.importedTokens.forEach { tok ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${tok.symbol} (${tok.networkName})", color = TextPrimary, fontSize = 11.sp)
                Text(tok.balanceFormatted, color = GreenOk, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun WalletTransferCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel, context: Context) {
    val activeNet = EvmNetworks.byId(ui.selectedNetworkId)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Send ${activeNet.nativeSymbol} on ${activeNet.name}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EvmNetworks.all.forEach { net ->
                FilterChip(
                    selected = ui.selectedNetworkId == net.id,
                    onClick = { viewModel.selectNetwork(net.id) },
                    label = { Text(net.shortName, fontSize = 10.sp) }
                )
            }
        }
        OutlinedTextField(
            value = ui.recipientInput,
            onValueChange = {
                viewModel.updateWalletInputs(recipient = it)
                if (it.trim().length == 42) viewModel.inspectRecipient(it)
            },
            label = { Text("Recipient 0x Address") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        ui.recipientInspection?.let { insp ->
            Text(
                if (insp.isContract) "Verified Contract (${insp.codeSizeBytes} bytes)" else "Verified EOA Wallet",
                color = if (insp.isContract) AmberWarn else GreenOk,
                fontSize = 11.sp
            )
        }
        OutlinedTextField(
            value = ui.amountInput,
            onValueChange = { viewModel.updateWalletInputs(amount = it) },
            label = { Text("Amount (${activeNet.nativeSymbol})") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(
            onClick = { viewModel.requestBiometricGate { viewModel.sendTransaction() } },
            enabled = !ui.sendingTx,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (ui.sendingTx) "Broadcasting..." else "Biometric Sign & Send")
        }
        ui.lastTxResult?.let { tx ->
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tx.explorerUrl)))
            }) {
                Text("View Tx on Explorer ->", color = SoftBlue, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun WalletFaucetsCard(ui: StudioUiState, context: Context) {
    val activeNet = EvmNetworks.byId(ui.selectedNetworkId)
    if (activeNet.faucets.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Free Testnet Faucets (${activeNet.name})", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        activeNet.faucets.forEach { f ->
            OutlinedButton(
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.url))) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("${f.name} — ${f.note}", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun WalletWeb3BrowserCard(ui: StudioUiState, viewModel: SolForgeStudioViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("In-App Web3 DApp Browser (MetaMask / EIP-1193)", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = ui.browserUrlInput,
                onValueChange = { viewModel.updateWalletInputs(browserUrl = it) },
                label = { Text("dApp URL") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = { viewModel.navigateBrowser(ui.browserUrlInput) }) {
                Text("Go", fontSize = 11.sp)
            }
        }
        DappWeb3View(
            walletAddress = ui.wallet?.address,
            unlockedPrivateKey = ui.unlockedPrivateKey,
            networkId = ui.selectedNetworkId,
            url = ui.browserLoadedUrl,
            heightDp = 300,
            onRequestBiometricSign = { _, onApproved -> viewModel.requestBiometricGate(onApproved) }
        )
    }
}

@Composable
private fun WalletAiInspectorCard(
    ui: StudioUiState,
    viewModel: SolForgeStudioViewModel,
    context: Context
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelBg)
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("AI Gas & Readiness Inspector", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (!ui.auth.isSignedIn) {
            GoogleSignInGateCard(
                featureName = "AI Wallet Inspector",
                busy = ui.auth.busy,
                error = ui.auth.error,
                onSignInClick = { viewModel.signInWithGoogle(context) }
            )
        } else {
            OutlinedTextField(
                value = ui.walletQuestionInput,
                onValueChange = { viewModel.updateWalletInputs(walletQuestion = it) },
                label = { Text("Optional Question (e.g., Am I funded for Sepolia?)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = { viewModel.inspectWalletWithAi() },
                enabled = !ui.inspectingWalletAi,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (ui.inspectingWalletAi) "Analyzing Public Balances..." else "Inspect Readiness with AI")
            }
        }

        ui.walletAiInspection?.let { rep ->
            Text(rep.summary, color = TextPrimary, fontSize = 12.sp)
            Text(rep.readinessAssessment, color = GreenOk, fontSize = 11.sp)
            rep.deploymentEstimates.forEach { est ->
                Text("• ${est.networkName}: ${est.estimatedDeployCost} (${est.note})", color = TextMuted, fontSize = 11.sp)
            }
        }
    }
}
