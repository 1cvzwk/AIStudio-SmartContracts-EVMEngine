package com.solforge.studio.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solforge.studio.BuildConfig
import com.solforge.studio.ai.*
import com.solforge.studio.auth.GoogleAuthManager
import com.solforge.studio.auth.GoogleAuthUiState
import com.solforge.studio.cloud.*
import com.solforge.studio.crypto.StoredWallet
import com.solforge.studio.crypto.WalletCryptoEngine
import com.solforge.studio.crypto.WalletVaultStorage
import com.solforge.studio.network.*
import com.solforge.studio.security.ScreenShieldManager
import com.solforge.studio.security.ScreenShieldState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class StudioTab(val label: String) {
    WORKSPACE("Workspace"),
    GENERATE("AI Studio"),
    DAPP("dApp"),
    DEPLOY("Deploy"),
    WALLET("Wallet"),
    GOOGLE_AI("AI Studio Web"),
    AUDIO("Audio")
}

data class ImportedTokenRecord(
    val id: String,
    val address: String,
    val symbol: String,
    val balanceFormatted: String,
    val networkName: String,
    val networkId: NetworkId
)

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.WORKSPACE,
    val apiBaseUrl: String = BuildConfig.SOLFORGE_API_BASE_URL,
    val auth: GoogleAuthUiState = GoogleAuthUiState(),
    val cloudSyncing: Boolean = false,
    val lastCloudSyncNote: String? = null,
    val aiConfig: AiEngineConfig = AiEngineConfig(),

    // Workspace state
    val projects: List<StudioProjectFolder> = defaultSeedProjects(),
    val activeProjectId: String = "starter-vault",
    val activeFileId: String = "f_contract_vault",
    val compiling: Boolean = false,
    val compileResult: CompileProjectResult? = null,
    val compileError: String? = null,
    val debugging: Boolean = false,
    val debugStatus: String? = null,
    val debugReport: AiDebugReportResult? = null,

    // AI Studio Project Generator state
    val generatePrompt: String = "Build an audited ERC-20 staking vault with time-locked rewards, owner pause guard, and Sepolia deployment README.",
    val generateProjectName: String = "StakingVaultPro",
    val generateBackendLang: String = "node",
    val generateAutoFix: Boolean = true,
    val generatingProject: Boolean = false,
    val generateStatusLog: List<String> = emptyList(),
    val generateThoughts: String = "",
    val generateError: String? = null,

    // dApp Studio state
    val dappPrompt: String = "Create a sleek dark-slate Web3 staking dashboard with connect wallet button, live contract balance card, deposit/withdraw forms, and transaction log.",
    val dappTheme: String = "dark",
    val dappArchetype: String = "auto",
    val generatingDapp: Boolean = false,
    val dappStatus: String? = null,
    val generatedDapp: AiGeneratedDappResult? = null,
    val dappError: String? = null,
    val showDappLivePreview: Boolean = true,

    // Deploy & Gas Optimizer state
    val selectedNetworkId: NetworkId = NetworkId.ETHEREUM_SEPOLIA,
    val deployModeSimulated: Boolean = true,
    val deploying: Boolean = false,
    val deployError: String? = null,
    val deployments: List<StudioDeploymentRecord> = emptyList(),
    val optimizingGas: Boolean = false,
    val gasReport: AiGasOptimizationResult? = null,

    // Wallet, Shield, Token Importer & Browser state
    val shield: ScreenShieldState = ScreenShieldState(),
    val wallet: StoredWallet? = null,
    val unlockedPrivateKey: String? = null,
    val unlockedMnemonic: String? = null,
    val qrBitmap: Bitmap? = null,
    val secretsRevealed: Boolean = false,
    val biometricPromptSignal: Int = 0,
    val createLabelInput: String = "SolForge Studio Vault",
    val importSecretInput: String = "",
    val lockPassphraseInput: String = "",
    val unlockPassphraseInput: String = "",
    val balances: List<NetworkBalanceInfo> = emptyList(),
    val refreshingBalances: Boolean = false,
    val tokenAddressInput: String = "",
    val importingToken: Boolean = false,
    val importedTokens: List<ImportedTokenRecord> = emptyList(),
    val recipientInput: String = "",
    val amountInput: String = "0.001",
    val calldataInput: String = "",
    val recipientInspection: RecipientInspection? = null,
    val sendingTx: Boolean = false,
    val lastTxResult: TransferResult? = null,
    val walletError: String? = null,
    val walletStatusNote: String? = null,
    val browserUrlInput: String = "https://remix.ethereum.org",
    val browserLoadedUrl: String = "https://remix.ethereum.org",
    val walletQuestionInput: String = "",
    val inspectingWalletAi: Boolean = false,
    val walletAiInspection: AiWalletInspection? = null
) {
    val activeProject: StudioProjectFolder
        get() = projects.firstOrNull { it.id == activeProjectId } ?: projects.first()

    val activeFile: StudioFileItem
        get() = activeProject.files.firstOrNull { it.id == activeFileId }
            ?: activeProject.files.first()

    val isWalletLocked: Boolean
        get() = wallet?.encrypted == true && unlockedPrivateKey == null
}

private fun defaultSeedProjects(): List<StudioProjectFolder> = listOf(
    StudioProjectFolder(
        id = "starter-vault",
        name = "SolForge Treasury Vault",
        description = "Audited Solidity 0.8.26 starter treasury contract with deposit & owner withdraw.",
        backendLanguage = "node",
        readyToDeploy = false,
        files = listOf(
            StudioFileItem(
                id = "f_contract_vault",
                path = "contracts/TreasuryVault.sol",
                content = """// SPDX-License-Identifier: MIT
pragma solidity ^0.8.26;

contract TreasuryVault {
    address public owner;
    mapping(address => uint256) public deposits;

    event Deposited(address indexed sender, uint256 amount);
    event Withdrawn(address indexed to, uint256 amount);

    error Unauthorized();
    error InsufficientBalance();

    constructor() {
        owner = msg.sender;
    }

    receive() external payable {
        deposits[msg.sender] += msg.value;
        emit Deposited(msg.sender, msg.value);
    }

    function deposit() external payable {
        deposits[msg.sender] += msg.value;
        emit Deposited(msg.sender, msg.value);
    }

    function withdraw(uint256 amount) external {
        if (msg.sender != owner) revert Unauthorized();
        if (address(this).balance < amount) revert InsufficientBalance();
        (bool ok, ) = payable(owner).call{value: amount}("");
        require(ok, "Transfer failed");
        emit Withdrawn(owner, amount);
    }
}"""
            ),
            StudioFileItem(
                id = "f_readme",
                path = "README.md",
                content = "# SolForge Treasury Vault\nCompile in Workspace, optimize gas in Deploy, or generate a Web3 dashboard in dApp."
            )
        )
    )
)

class SolForgeStudioViewModel : ViewModel() {
    private val _ui = MutableStateFlow(StudioUiState())
    val ui: StateFlow<StudioUiState> = _ui.asStateFlow()

    private var vaultStorage: WalletVaultStorage? = null
    private var shieldManager: ScreenShieldManager? = null
    private var googleAuthManager: GoogleAuthManager? = null
    private val cloudRepo = FirestoreStudioRepository()

    private var pendingBiometricAction: (() -> Unit)? = null

    fun attachDependencies(
        context: Context,
        shield: ScreenShieldManager,
        authMgr: GoogleAuthManager
    ) {
        if (vaultStorage == null) {
            val storage = WalletVaultStorage(context)
            vaultStorage = storage
            val savedUrl = storage.loadApiBaseUrl()?.takeIf { it.isNotBlank() }
                ?: BuildConfig.SOLFORGE_API_BASE_URL
            val savedWallet = storage.loadWallet()
            _ui.update {
                it.copy(
                    apiBaseUrl = savedUrl,
                    wallet = savedWallet,
                    unlockedPrivateKey = if (savedWallet?.encrypted == false) savedWallet.privateKey else null,
                    unlockedMnemonic = if (savedWallet?.encrypted == false) savedWallet.mnemonic else null,
                    qrBitmap = savedWallet?.let { w -> QrCodeGenerator.generateQrBitmap(w.address) }
                )
            }
            if (savedWallet != null) {
                refreshBalances()
            }
        }

        if (shieldManager == null) {
            shieldManager = shield
            viewModelScope.launch {
                shield.state.collectLatest { st ->
                    _ui.update {
                        it.copy(
                            shield = st,
                            secretsRevealed = if (st.shouldMaskSecretsOverlay || st.screenshotAttemptCount > it.shield.screenshotAttemptCount) false else it.secretsRevealed
                        )
                    }
                }
            }
        }

        if (googleAuthManager == null) {
            googleAuthManager = authMgr
            viewModelScope.launch {
                authMgr.authState.collectLatest { authSt ->
                    val prevSignedIn = _ui.value.auth.isSignedIn
                    _ui.update { it.copy(auth = authSt) }
                    if (authSt.isSignedIn && !prevSignedIn && authSt.uid != null) {
                        syncWithCloudOnSignIn(
                            uid = authSt.uid,
                            email = authSt.email.orEmpty(),
                            name = authSt.displayName.orEmpty(),
                            photo = authSt.photoUrl.orEmpty()
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        _ui.update { it.copy(activeTab = tab) }
    }

    fun updateApiBaseUrl(url: String) {
        val cleaned = url.trim().ifBlank { BuildConfig.SOLFORGE_API_BASE_URL }
        vaultStorage?.saveApiBaseUrl(cleaned)
        _ui.update { it.copy(apiBaseUrl = cleaned) }
    }

    fun updateAiConfig(provider: String, model: String, openRouterKey: String) {
        val updated = AiEngineConfig(
            provider = provider,
            model = model,
            openRouterApiKey = openRouterKey
        )
        _ui.update { it.copy(aiConfig = updated) }
        val authSt = _ui.value.auth
        if (authSt.isSignedIn && authSt.uid != null) {
            viewModelScope.launch {
                cloudRepo.upsertUserProfile(
                    uid = authSt.uid,
                    email = authSt.email.orEmpty(),
                    displayName = authSt.displayName.orEmpty(),
                    photoUrl = authSt.photoUrl.orEmpty(),
                    aiProvider = updated.provider,
                    aiModel = updated.model
                )
            }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        val mgr = googleAuthManager ?: return
        viewModelScope.launch {
            mgr.signInWithGoogle(activityContext)
        }
    }

    fun signOutGoogle() {
        val mgr = googleAuthManager ?: return
        viewModelScope.launch {
            mgr.signOut()
            _ui.update { it.copy(lastCloudSyncNote = "Signed out of Google Account") }
        }
    }

    private fun syncWithCloudOnSignIn(uid: String, email: String, name: String, photo: String) {
        viewModelScope.launch {
            _ui.update { it.copy(cloudSyncing = true) }
            runCatching {
                val ai = _ui.value.aiConfig
                cloudRepo.upsertUserProfile(uid, email, name, photo, ai.provider, ai.model)
                val cloudProjects = cloudRepo.loadCloudProjects(uid)
                if (cloudProjects.isNotEmpty()) {
                    val first = cloudProjects.first()
                    _ui.update {
                        it.copy(
                            projects = cloudProjects,
                            activeProjectId = first.id,
                            activeFileId = first.files.firstOrNull()?.id ?: "",
                            lastCloudSyncNote = "Synced ${cloudProjects.size} project(s) from Firestore"
                        )
                    }
                } else {
                    _ui.value.projects.forEach { proj -> cloudRepo.saveCloudProject(uid, proj) }
                    _ui.update { it.copy(lastCloudSyncNote = "Workspace synced to Cloud Firestore") }
                }
            }.onFailure { err ->
                _ui.update { it.copy(lastCloudSyncNote = "Cloud sync note: ${err.message}") }
            }
            _ui.update { it.copy(cloudSyncing = false) }
        }
    }

    fun saveActiveProjectToCloud() {
        val uid = _ui.value.auth.uid ?: return
        val proj = _ui.value.activeProject
        viewModelScope.launch {
            _ui.update { it.copy(cloudSyncing = true) }
            cloudRepo.saveCloudProject(uid, proj)
            _ui.update { it.copy(cloudSyncing = false, lastCloudSyncNote = "Saved '${proj.name}' to Firestore") }
        }
    }

    // --- Workspace Actions ---
    fun selectProject(projectId: String) {
        val proj = _ui.value.projects.firstOrNull { it.id == projectId } ?: return
        _ui.update {
            it.copy(
                activeProjectId = proj.id,
                activeFileId = proj.files.firstOrNull()?.id ?: "",
                compileResult = null,
                compileError = null,
                debugReport = null
            )
        }
    }

    fun selectFile(fileId: String) {
        _ui.update { it.copy(activeFileId = fileId, debugReport = null) }
    }

    fun updateActiveFileContent(newCode: String) {
        val projId = _ui.value.activeProjectId
        val fileId = _ui.value.activeFileId
        _ui.update { st ->
            val updatedProjects = st.projects.map { proj ->
                if (proj.id != projId) proj
                else proj.copy(
                    files = proj.files.map { f ->
                        if (f.id == fileId) f.copy(content = newCode, updatedAt = System.currentTimeMillis()) else f
                    },
                    updatedAt = System.currentTimeMillis()
                )
            }
            st.copy(projects = updatedProjects)
        }
    }

    fun compileActiveProject() {
        val st = _ui.value
        val solFiles = st.activeProject.files.filter { it.path.endsWith(".sol") }
        if (solFiles.isEmpty()) {
            _ui.update { it.copy(compileError = "No .sol Solidity file in this project.") }
            return
        }
        val entry = st.activeFile.takeIf { it.path.endsWith(".sol") } ?: solFiles.first()
        viewModelScope.launch {
            _ui.update { it.copy(compiling = true, compileError = null) }
            runCatching {
                SolForgeApiClient.compileSolidity(
                    baseUrl = st.apiBaseUrl,
                    entryPath = entry.path,
                    files = solFiles
                )
            }.onSuccess { res ->
                _ui.update { it.copy(compiling = false, compileResult = res) }
            }.onFailure { err ->
                _ui.update { it.copy(compiling = false, compileError = err.message) }
            }
        }
    }

    fun runAiDebugOnActiveFile() {
        val st = _ui.value
        val authMgr = googleAuthManager ?: return
        if (!st.auth.isSignedIn) {
            _ui.update { it.copy(compileError = "Sign in with Google to use AI Auto-Debug.") }
            return
        }
        val file = st.activeFile
        val errors = st.compileResult?.diagnostics
            ?.filter { it.severity == "error" }
            ?.joinToString("\n") { "${it.sourceFile}:${it.line ?: 0} ${it.message}" }
            .orEmpty()

        viewModelScope.launch {
            _ui.update { it.copy(debugging = true, debugStatus = "Authenticating with AI Studio...", debugReport = null) }
            runCatching {
                val token = authMgr.getIdToken(false)
                    ?: throw IllegalStateException("Please sign in with Google first.")
                SolForgeApiClient.streamDebugFile(
                    baseUrl = st.apiBaseUrl,
                    idToken = token,
                    aiConfig = st.aiConfig,
                    filePath = file.path,
                    code = file.content,
                    compilerErrors = errors,
                    projectContext = st.activeProject.name,
                    onStatus = { msg -> _ui.update { it.copy(debugStatus = msg) } }
                )
            }.onSuccess { report ->
                _ui.update { it.copy(debugging = false, debugStatus = null, debugReport = report) }
            }.onFailure { err ->
                _ui.update { it.copy(debugging = false, debugStatus = err.message) }
            }
        }
    }

    fun applyDebugFix() {
        val fixed = _ui.value.debugReport?.fixedCode ?: return
        if (fixed.isBlank()) return
        updateActiveFileContent(fixed)
        _ui.update { it.copy(debugReport = null, debugStatus = "Applied AI fix to editor.") }
        compileActiveProject()
    }

    // --- Tab 2: AI Studio Generator ---
    fun updateGenerateFields(prompt: String, name: String, backend: String, autoFix: Boolean) {
        _ui.update {
            it.copy(
                generatePrompt = prompt,
                generateProjectName = name,
                generateBackendLang = backend,
                generateAutoFix = autoFix
            )
        }
    }

    fun generateFullProjectWithAi() {
        val st = _ui.value
        val authMgr = googleAuthManager ?: return
        if (!st.auth.isSignedIn) {
            _ui.update { it.copy(generateError = "Sign in with Google to run AI Studio Generator.") }
            return
        }
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    generatingProject = true,
                    generateError = null,
                    generateStatusLog = listOf("Connecting to SolForge AI Studio..."),
                    generateThoughts = ""
                )
            }
            runCatching {
                val token = authMgr.getIdToken(false)
                    ?: throw IllegalStateException("Google authentication token unavailable.")
                SolForgeApiClient.streamGenerateProject(
                    baseUrl = st.apiBaseUrl,
                    idToken = token,
                    aiConfig = st.aiConfig,
                    prompt = st.generatePrompt,
                    projectName = st.generateProjectName,
                    backendLanguage = st.generateBackendLang,
                    targetNetworks = listOf("ethereum-sepolia", "polygon-amoy"),
                    onStatus = { stage, message ->
                        _ui.update {
                            it.copy(generateStatusLog = (it.generateStatusLog + "[$stage] $message").takeLast(14))
                        }
                    },
                    onThought = { chunk ->
                        _ui.update { it.copy(generateThoughts = (it.generateThoughts + chunk).takeLast(3500)) }
                    }
                )
            }.onSuccess { gen ->
                var finalFiles = gen.files
                var finalCompile = gen.compileResult
                var ready = gen.readyToDeploy

                // Auto-fix pass if compile failed and auto-fix toggle is enabled
                if (st.generateAutoFix && finalCompile != null && !finalCompile.ok) {
                    val brokenSol = finalFiles.firstOrNull { it.path.endsWith(".sol") }
                    val token = authMgr.getIdToken(false)
                    if (brokenSol != null && token != null) {
                        _ui.update {
                            it.copy(generateStatusLog = it.generateStatusLog + "[autofix] Running AI repair on compile error...")
                        }
                        runCatching {
                            val errText = finalCompile!!.diagnostics.joinToString("\n") { d -> d.message }
                            val fix = SolForgeApiClient.streamDebugFile(
                                baseUrl = st.apiBaseUrl,
                                idToken = token,
                                aiConfig = st.aiConfig,
                                filePath = brokenSol.path,
                                code = brokenSol.content,
                                compilerErrors = errText,
                                projectContext = gen.projectName,
                                onStatus = {}
                            )
                            if (fix.hasChanges && fix.fixedCode.isNotBlank()) {
                                finalFiles = finalFiles.map { f ->
                                    if (f.id == brokenSol.id) f.copy(content = fix.fixedCode) else f
                                }
                                val recomp = SolForgeApiClient.compileSolidity(
                                    baseUrl = st.apiBaseUrl,
                                    entryPath = brokenSol.path,
                                    files = finalFiles.filter { it.path.endsWith(".sol") }
                                )
                                finalCompile = recomp
                                ready = recomp.ok
                            }
                        }
                    }
                }

                val newProjId = "proj_${System.currentTimeMillis()}"
                val newProj = StudioProjectFolder(
                    id = newProjId,
                    name = gen.projectName.ifBlank { st.generateProjectName },
                    description = gen.summary,
                    backendLanguage = st.generateBackendLang,
                    readyToDeploy = ready,
                    files = finalFiles
                )
                val firstFileId = finalFiles.firstOrNull { it.path.endsWith(".sol") }?.id
                    ?: finalFiles.firstOrNull()?.id.orEmpty()

                _ui.update {
                    it.copy(
                        generatingProject = false,
                        projects = listOf(newProj) + it.projects,
                        activeProjectId = newProjId,
                        activeFileId = firstFileId,
                        compileResult = finalCompile,
                        activeTab = StudioTab.WORKSPACE
                    )
                }
                val uid = _ui.value.auth.uid
                if (uid != null) {
                    cloudRepo.saveCloudProject(uid, newProj)
                }
            }.onFailure { err ->
                _ui.update { it.copy(generatingProject = false, generateError = err.message) }
            }
        }
    }

    // --- Tab 3: dApp Studio ---
    fun updateDappPrompt(prompt: String, theme: String, archetype: String) {
        _ui.update { it.copy(dappPrompt = prompt, dappTheme = theme, dappArchetype = archetype) }
    }

    fun toggleDappPreview(show: Boolean) {
        _ui.update { it.copy(showDappLivePreview = show) }
    }

    fun generateDappWithAi() {
        val st = _ui.value
        val authMgr = googleAuthManager ?: return
        if (!st.auth.isSignedIn) {
            _ui.update { it.copy(dappError = "Sign in with Google to generate interactive dApps with AI.") }
            return
        }
        val activeContract = st.compileResult?.contracts?.firstOrNull()
        val solFile = st.activeProject.files.firstOrNull { it.path.endsWith(".sol") }
        val deployedAddr = st.deployments.firstOrNull()?.address ?: "0x0000000000000000000000000000000000000000"
        val net = EvmNetworks.byId(st.selectedNetworkId)

        viewModelScope.launch {
            _ui.update { it.copy(generatingDapp = true, dappStatus = "Generating dApp UI...", dappError = null) }
            runCatching {
                val token = authMgr.getIdToken(false)
                    ?: throw IllegalStateException("Please sign in with Google first.")
                SolForgeApiClient.streamGenerateDapp(
                    baseUrl = st.apiBaseUrl,
                    idToken = token,
                    aiConfig = st.aiConfig,
                    contractName = activeContract?.name ?: st.activeProject.name,
                    contractAddress = deployedAddr,
                    abiJson = activeContract?.abiJson ?: "[]",
                    sourceCode = solFile?.content.orEmpty(),
                    networkId = net.id.rawId,
                    prompt = st.dappPrompt,
                    theme = st.dappTheme,
                    archetype = st.dappArchetype,
                    onStatus = { msg -> _ui.update { it.copy(dappStatus = msg) } }
                )
            }.onSuccess { dapp ->
                _ui.update {
                    it.copy(
                        generatingDapp = false,
                        dappStatus = null,
                        generatedDapp = dapp,
                        showDappLivePreview = true
                    )
                }
            }.onFailure { err ->
                _ui.update { it.copy(generatingDapp = false, dappStatus = null, dappError = err.message) }
            }
        }
    }

    // --- Tab 4: Deploy & Gas Optimizer ---
    fun setDeploySimulated(simulated: Boolean) {
        _ui.update { it.copy(deployModeSimulated = simulated, deployError = null) }
    }

    fun optimizeGasWithAi() {
        val st = _ui.value
        val authMgr = googleAuthManager ?: return
        if (!st.auth.isSignedIn) {
            _ui.update { it.copy(deployError = "Sign in with Google to use AI Gas Optimizer.") }
            return
        }
        val solFile = st.activeFile.takeIf { it.path.endsWith(".sol") }
            ?: st.activeProject.files.firstOrNull { it.path.endsWith(".sol") }
            ?: return
        val artifact = st.compileResult?.contracts?.firstOrNull()
        val net = EvmNetworks.byId(st.selectedNetworkId)

        viewModelScope.launch {
            _ui.update { it.copy(optimizingGas = true, deployError = null) }
            runCatching {
                val token = authMgr.getIdToken(false)
                    ?: throw IllegalStateException("Google authentication token unavailable.")
                SolForgeApiClient.optimizeGas(
                    baseUrl = st.apiBaseUrl,
                    idToken = token,
                    aiConfig = st.aiConfig,
                    filePath = solFile.path,
                    code = solFile.content,
                    targetNetwork = net.name,
                    bytecodeSizeBytes = artifact?.bytecodeSizeBytes,
                    estimatedDeployGas = artifact?.estimatedDeployGas
                )
            }.onSuccess { rep ->
                _ui.update { it.copy(optimizingGas = false, gasReport = rep) }
            }.onFailure { err ->
                _ui.update { it.copy(optimizingGas = false, deployError = err.message) }
            }
        }
    }

    fun applyGasOptimization() {
        val opt = _ui.value.gasReport ?: return
        if (!opt.hasCodeChanges || opt.optimizedCode.isBlank()) return
        val solFile = _ui.value.activeProject.files.firstOrNull { it.path.endsWith(".sol") } ?: return
        selectFile(solFile.id)
        updateActiveFileContent(opt.optimizedCode)
        compileActiveProject()
    }

    fun deployCompiledContract() {
        val st = _ui.value
        val artifact = st.compileResult?.contracts?.firstOrNull()
        if (artifact == null) {
            _ui.update { it.copy(deployError = "Compile the smart contract first in Workspace.") }
            return
        }
        val net = EvmNetworks.byId(st.selectedNetworkId)
        if (st.deployModeSimulated) {
            val hexChars = "0123456789abcdef"
            fun rndHex(len: Int) = "0x" + (1..len).map { hexChars.random() }.joinToString("")
            val rec = StudioDeploymentRecord(
                id = "dep_${System.currentTimeMillis()}",
                projectId = st.activeProject.id,
                contractName = artifact.name,
                sourcePath = artifact.sourcePath,
                networkId = net.id.rawId,
                networkName = "${net.name} (Simulated)",
                chainId = net.chainId,
                address = rndHex(40),
                txHash = rndHex(64),
                explorerUrl = "${net.explorerBaseUrl}",
                abiJson = artifact.abiJson,
                timestamp = System.currentTimeMillis(),
                simulated = true
            )
            _ui.update { it.copy(deployments = listOf(rec) + it.deployments, deployError = null) }
            return
        }

        val pk = st.unlockedPrivateKey
        if (pk.isNullOrBlank()) {
            _ui.update { it.copy(deployError = "Unlock or create an Android Wallet in the Wallet tab for live deployment.") }
            return
        }

        viewModelScope.launch {
            _ui.update { it.copy(deploying = true, deployError = null) }
            runCatching {
                EvmRpcClient.deployCompiledContract(net, pk, artifact.bytecode)
            }.onSuccess { res ->
                val rec = StudioDeploymentRecord(
                    id = "dep_${System.currentTimeMillis()}",
                    projectId = st.activeProject.id,
                    contractName = artifact.name,
                    sourcePath = artifact.sourcePath,
                    networkId = net.id.rawId,
                    networkName = net.name,
                    chainId = net.chainId,
                    address = res.contractAddress,
                    txHash = res.txHash,
                    explorerUrl = res.explorerUrl,
                    abiJson = artifact.abiJson,
                    timestamp = System.currentTimeMillis(),
                    simulated = false
                )
                _ui.update { it.copy(deploying = false, deployments = listOf(rec) + it.deployments) }
            }.onFailure { err ->
                _ui.update { it.copy(deploying = false, deployError = err.message) }
            }
        }
    }

    // --- Tab 5: Wallet Actions ---
    fun updateWalletInputs(
        createLabel: String? = null,
        importSecret: String? = null,
        lockPass: String? = null,
        unlockPass: String? = null,
        tokenAddress: String? = null,
        recipient: String? = null,
        amount: String? = null,
        calldata: String? = null,
        browserUrl: String? = null,
        walletQuestion: String? = null
    ) {
        _ui.update {
            it.copy(
                createLabelInput = createLabel ?: it.createLabelInput,
                importSecretInput = importSecret ?: it.importSecretInput,
                lockPassphraseInput = lockPass ?: it.lockPassphraseInput,
                unlockPassphraseInput = unlockPass ?: it.unlockPassphraseInput,
                tokenAddressInput = tokenAddress ?: it.tokenAddressInput,
                recipientInput = recipient ?: it.recipientInput,
                amountInput = amount ?: it.amountInput,
                calldataInput = calldata ?: it.calldataInput,
                browserUrlInput = browserUrl ?: it.browserUrlInput,
                walletQuestionInput = walletQuestion ?: it.walletQuestionInput
            )
        }
    }

    fun selectNetwork(networkId: NetworkId) {
        _ui.update { it.copy(selectedNetworkId = networkId) }
        inspectRecipient(_ui.value.recipientInput)
    }

    fun createNewWallet() {
        runCatching {
            val w = WalletCryptoEngine.createWallet(_ui.value.createLabelInput)
            vaultStorage?.saveWallet(w)
            _ui.update {
                it.copy(
                    wallet = w,
                    unlockedPrivateKey = w.privateKey,
                    unlockedMnemonic = w.mnemonic,
                    qrBitmap = QrCodeGenerator.generateQrBitmap(w.address),
                    secretsRevealed = false,
                    walletError = null,
                    walletStatusNote = "Generated 12-word BIP-39 wallet inside Keystore Vault."
                )
            }
            refreshBalances()
        }.onFailure { e -> _ui.update { it.copy(walletError = e.message) } }
    }

    fun importWallet() {
        runCatching {
            val w = WalletCryptoEngine.importFromSecret(_ui.value.importSecretInput, _ui.value.createLabelInput)
            vaultStorage?.saveWallet(w)
            _ui.update {
                it.copy(
                    wallet = w,
                    unlockedPrivateKey = if (w.encrypted) null else w.privateKey,
                    unlockedMnemonic = if (w.encrypted) null else w.mnemonic,
                    qrBitmap = QrCodeGenerator.generateQrBitmap(w.address),
                    importSecretInput = "",
                    secretsRevealed = false,
                    walletError = null,
                    walletStatusNote = "Imported wallet successfully."
                )
            }
            refreshBalances()
        }.onFailure { e -> _ui.update { it.copy(walletError = e.message) } }
    }

    fun lockWalletWithPassphrase() {
        val st = _ui.value
        val w = st.wallet ?: return
        runCatching {
            val enc = WalletCryptoEngine.encryptWallet(
                wallet = w,
                activePrivateKey = st.unlockedPrivateKey,
                activeMnemonic = st.unlockedMnemonic,
                passphrase = st.lockPassphraseInput
            )
            vaultStorage?.saveWallet(enc)
            _ui.update {
                it.copy(
                    wallet = enc,
                    unlockedPrivateKey = null,
                    unlockedMnemonic = null,
                    lockPassphraseInput = "",
                    secretsRevealed = false,
                    walletError = null,
                    walletStatusNote = "Encrypted with PBKDF2 + AES-256-GCM."
                )
            }
        }.onFailure { e -> _ui.update { it.copy(walletError = e.message) } }
    }

    fun unlockWallet() {
        val st = _ui.value
        val w = st.wallet ?: return
        runCatching {
            val (pk, mn) = WalletCryptoEngine.decryptWallet(w, st.unlockPassphraseInput)
            _ui.update {
                it.copy(
                    unlockedPrivateKey = pk,
                    unlockedMnemonic = mn,
                    unlockPassphraseInput = "",
                    walletError = null,
                    walletStatusNote = "Vault unlocked for signing."
                )
            }
        }.onFailure { e -> _ui.update { it.copy(walletError = e.message) } }
    }

    fun lockSessionNow() {
        if (_ui.value.wallet?.encrypted == true) {
            _ui.update {
                it.copy(
                    unlockedPrivateKey = null,
                    unlockedMnemonic = null,
                    secretsRevealed = false,
                    walletStatusNote = "Session keys cleared from RAM."
                )
            }
        }
    }

    fun deleteWallet() {
        vaultStorage?.saveWallet(null)
        _ui.update {
            it.copy(
                wallet = null,
                unlockedPrivateKey = null,
                unlockedMnemonic = null,
                qrBitmap = null,
                balances = emptyList(),
                importedTokens = emptyList(),
                secretsRevealed = false,
                walletStatusNote = "Local vault wiped."
            )
        }
    }

    fun requestBiometricGate(onApproved: () -> Unit) {
        pendingBiometricAction = onApproved
        _ui.update { it.copy(biometricPromptSignal = it.biometricPromptSignal + 1) }
    }

    fun onBiometricAuthResult(succeeded: Boolean) {
        val action = pendingBiometricAction
        pendingBiometricAction = null
        if (succeeded) action?.invoke()
        else _ui.update { it.copy(walletError = "Biometric verification was cancelled.") }
    }

    fun toggleSecretVisibilityWithBiometric() {
        if (_ui.value.secretsRevealed) {
            _ui.update { it.copy(secretsRevealed = false) }
            return
        }
        requestBiometricGate {
            _ui.update { it.copy(secretsRevealed = true) }
        }
    }

    fun copySafe(label: String, value: String, isSensitive: Boolean) {
        shieldManager?.copyWithProtection(label, value, isSensitive)
        _ui.update {
            it.copy(
                walletStatusNote = if (isSensitive) "$label copied with EXTRA_IS_SENSITIVE (auto-wipes in 45s)" else "$label copied."
            )
        }
    }

    fun refreshBalances() {
        val addr = _ui.value.wallet?.address ?: return
        viewModelScope.launch {
            _ui.update { it.copy(refreshingBalances = true) }
            val list = EvmRpcClient.fetchAllBalances(addr)
            _ui.update { it.copy(refreshingBalances = false, balances = list) }
        }
    }

    fun importTokenByAddress() {
        val st = _ui.value
        val owner = st.wallet?.address ?: return
        val net = EvmNetworks.byId(st.selectedNetworkId)
        viewModelScope.launch {
            _ui.update { it.copy(importingToken = true, walletError = null) }
            runCatching {
                EvmRpcClient.importTokenByAddress(net, st.tokenAddressInput, owner)
            }.onSuccess { (foundNet, sym, bal) ->
                val rec = ImportedTokenRecord(
                    id = "tok_${System.currentTimeMillis()}",
                    address = st.tokenAddressInput.trim(),
                    symbol = sym,
                    balanceFormatted = bal,
                    networkName = foundNet.name,
                    networkId = foundNet.id
                )
                _ui.update {
                    it.copy(
                        importingToken = false,
                        tokenAddressInput = "",
                        importedTokens = listOf(rec) + it.importedTokens.filterNot { existing ->
                            existing.address.equals(rec.address, ignoreCase = true)
                        },
                        walletStatusNote = "Imported $sym on ${foundNet.name} (Balance: $bal)"
                    )
                }
            }.onFailure { err ->
                _ui.update { it.copy(importingToken = false, walletError = err.message) }
            }
        }
    }

    fun inspectRecipient(addr: String) {
        val net = EvmNetworks.byId(_ui.value.selectedNetworkId)
        viewModelScope.launch {
            val res = runCatching { EvmRpcClient.inspectRecipientAddress(net, addr) }.getOrNull()
            _ui.update { it.copy(recipientInspection = res) }
        }
    }

    fun sendTransaction() {
        val st = _ui.value
        val pk = st.unlockedPrivateKey ?: run {
            _ui.update { it.copy(walletError = "Unlock wallet first.") }
            return
        }
        val net = EvmNetworks.byId(st.selectedNetworkId)
        viewModelScope.launch {
            _ui.update { it.copy(sendingTx = true, walletError = null) }
            runCatching {
                EvmRpcClient.sendNativeTransfer(
                    network = net,
                    privateKey = pk,
                    toAddress = st.recipientInput,
                    amountEth = st.amountInput,
                    calldataHex = st.calldataInput
                )
            }.onSuccess { res ->
                _ui.update {
                    it.copy(
                        sendingTx = false,
                        lastTxResult = res,
                        walletStatusNote = "Broadcast transaction ${res.txHash.take(14)}..."
                    )
                }
                refreshBalances()
            }.onFailure { err ->
                _ui.update { it.copy(sendingTx = false, walletError = err.message) }
            }
        }
    }

    fun navigateBrowser(url: String) {
        val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        _ui.update { it.copy(browserUrlInput = clean, browserLoadedUrl = clean) }
    }

    fun inspectWalletWithAi() {
        val st = _ui.value
        val authMgr = googleAuthManager ?: return
        val addr = st.wallet?.address ?: return
        if (!st.auth.isSignedIn) {
            _ui.update { it.copy(walletError = "Sign in with Google to use AI Wallet Inspector.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(inspectingWalletAi = true, walletError = null) }
            runCatching {
                val token = authMgr.getIdToken(false)
                    ?: throw IllegalStateException("Please sign in with Google first.")
                val balArr = JSONArray().apply {
                    st.balances.forEach { b ->
                        put(JSONObject().apply {
                            put("networkName", b.network.name)
                            put("symbol", b.network.nativeSymbol)
                            put("balanceFormatted", b.balanceFormatted)
                            put("gasPriceGwei", b.gasPriceGwei)
                        })
                    }
                }
                SolForgeApiClient.inspectWalletWithAi(
                    baseUrl = st.apiBaseUrl,
                    idToken = token,
                    aiConfig = st.aiConfig,
                    publicAddress = addr,
                    balancesJsonArray = balArr,
                    deployedCount = st.deployments.size,
                    question = st.walletQuestionInput.takeIf { it.isNotBlank() }
                )
            }.onSuccess { rep ->
                _ui.update { it.copy(inspectingWalletAi = false, walletAiInspection = rep) }
            }.onFailure { err ->
                _ui.update { it.copy(inspectingWalletAi = false, walletError = err.message) }
            }
        }
    }
}
