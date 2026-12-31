package com.solforge.studio.ai

import com.solforge.studio.cloud.StudioFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class AiModelPreset(
    val id: String,
    val label: String,
    val provider: String
)

object AiCatalog {
    val googleModels = listOf(
        AiModelPreset("gemini-helium", "Gemini Helium (Balanced)", "google"),
        AiModelPreset("gemini-4-hydrogen", "Gemini 4 Hydrogen (Architecture)", "google"),
        AiModelPreset("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite (Fast)", "google")
    )

    val openRouterFreeModels = listOf(
        AiModelPreset("openrouter/free", "OpenRouter Free Auto-Router", "openrouter"),
        AiModelPreset("prime-intellect/intellect-4:free", "INTELLECT-4 (Coding)", "openrouter"),
        AiModelPreset("google/gemma-4-31b-it:free", "Gemma 4 31B (Free)", "openrouter")
    )
}

data class AiEngineConfig(
    val provider: String = "google",
    val model: String = "gemini-helium",
    val openRouterApiKey: String = ""
)

data class CompiledContractArtifact(
    val name: String,
    val sourcePath: String,
    val abiJson: String,
    val bytecode: String,
    val bytecodeSizeBytes: Int,
    val estimatedDeployGas: String?
)

data class CompileDiagnosticItem(
    val severity: String,
    val message: String,
    val sourceFile: String,
    val line: Int?
)

data class CompileProjectResult(
    val ok: Boolean,
    val compilerVersion: String,
    val entryPath: String,
    val contracts: List<CompiledContractArtifact>,
    val diagnostics: List<CompileDiagnosticItem>
)

data class AiDebugIssueItem(
    val severity: String,
    val title: String,
    val explanation: String,
    val line: Int?
)

data class AiDebugReportResult(
    val summary: String,
    val fixedCode: String,
    val hasChanges: Boolean,
    val issues: List<AiDebugIssueItem>
)

data class AiGasOptTipItem(
    val title: String,
    val estimatedSavingsGas: String,
    val explanation: String
)

data class AiGasOptimizationResult(
    val summary: String,
    val estimatedSavingsPercent: String,
    val recommendedOptimizerRuns: Int,
    val recommendedEvmVersion: String,
    val optimizedCode: String,
    val hasCodeChanges: Boolean,
    val tips: List<AiGasOptTipItem>
)

data class AiGeneratedProjectResult(
    val projectName: String,
    val summary: String,
    val deploymentNotes: String,
    val files: List<StudioFileItem>,
    val compileResult: CompileProjectResult?,
    val readyToDeploy: Boolean
)

data class AiGeneratedDappResult(
    val dappTitle: String,
    val summary: String,
    val previewHtml: String,
    val files: List<StudioFileItem>
)

data class AiDeploymentEstimate(
    val networkName: String,
    val estimatedDeployCost: String,
    val canDeployNow: Boolean,
    val note: String
)

data class AiWalletInspection(
    val summary: String,
    val readinessAssessment: String,
    val deploymentEstimates: List<AiDeploymentEstimate>,
    val recommendations: List<String>,
    val securityChecklist: List<String>
)

/**
 * Connects the Android Studio app directly to all SolForge backend AI Studio
 * and Solidity compiler endpoints using the user's Firebase Google ID token.
 */
object SolForgeApiClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun JSONObject.putAiConfig(cfg: AiEngineConfig) {
        put("aiConfig", JSONObject().apply {
            put("provider", cfg.provider)
            put("model", cfg.model)
        })
    }

    private fun Request.Builder.withAuthHeaders(
        idToken: String?,
        cfg: AiEngineConfig
    ): Request.Builder {
        if (!idToken.isNullOrBlank()) {
            header("Authorization", "Bearer $idToken")
        }
        if (cfg.provider == "openrouter" && cfg.openRouterApiKey.isNotBlank()) {
            header("x-openrouter-api-key", cfg.openRouterApiKey.trim())
        }
        return this
    }

    private fun parseCompileJson(json: JSONObject): CompileProjectResult {
        val contractsArr = json.optJSONArray("contracts") ?: JSONArray()
        val contracts = buildList {
            for (i in 0 until contractsArr.length()) {
                val c = contractsArr.getJSONObject(i)
                add(
                    CompiledContractArtifact(
                        name = c.optString("name"),
                        sourcePath = c.optString("sourcePath"),
                        abiJson = (c.optJSONArray("abi") ?: JSONArray()).toString(),
                        bytecode = c.optString("bytecode"),
                        bytecodeSizeBytes = c.optInt("bytecodeSizeBytes", 0),
                        estimatedDeployGas = c.optString("estimatedDeployGas").ifBlank { null }
                    )
                )
            }
        }
        val diagArr = json.optJSONArray("diagnostics") ?: JSONArray()
        val diags = buildList {
            for (i in 0 until diagArr.length()) {
                val d = diagArr.getJSONObject(i)
                add(
                    CompileDiagnosticItem(
                        severity = d.optString("severity", "error"),
                        message = d.optString("message"),
                        sourceFile = d.optString("sourceFile"),
                        line = if (d.isNull("line")) null else d.optInt("line")
                    )
                )
            }
        }
        return CompileProjectResult(
            ok = json.optBoolean("ok", false),
            compilerVersion = json.optString("compilerVersion", "solc"),
            entryPath = json.optString("entryPath", ""),
            contracts = contracts,
            diagnostics = diags
        )
    }

    suspend fun compileSolidity(
        baseUrl: String,
        entryPath: String,
        files: List<StudioFileItem>,
        optimizerEnabled: Boolean = true,
        optimizerRuns: Int = 200,
        evmVersion: String = "cancun"
    ): CompileProjectResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("entryPath", entryPath)
            put("optimizerEnabled", optimizerEnabled)
            put("optimizerRuns", optimizerRuns)
            put("evmVersion", evmVersion)
            put("files", JSONArray().apply {
                files.forEach { f ->
                    put(JSONObject().apply {
                        put("path", f.path)
                        put("content", f.content)
                    })
                }
            })
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/compile")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "Compile failed (HTTP ${resp.code}).")
            }
            parseCompileJson(JSONObject(raw))
        }
    }

    suspend fun streamGenerateProject(
        baseUrl: String,
        idToken: String,
        aiConfig: AiEngineConfig,
        prompt: String,
        projectName: String,
        backendLanguage: String,
        targetNetworks: List<String>,
        onStatus: (stage: String, message: String) -> Unit,
        onThought: (String) -> Unit
    ): AiGeneratedProjectResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("prompt", prompt)
            put("projectName", projectName)
            put("backendLanguage", backendLanguage)
            put("targetNetworks", JSONArray(targetNetworks))
            put("optimizerEnabled", true)
            put("optimizerRuns", 200)
            put("evmVersion", "cancun")
            putAiConfig(aiConfig)
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/ai/generate-project/stream")
            .withAuthHeaders(idToken, aiConfig)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        var finalResult: AiGeneratedProjectResult? = null

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string().orEmpty()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "AI Studio failed (HTTP ${resp.code}).")
            }
            val stream = resp.body?.byteStream()
                ?: throw IllegalStateException("Empty streaming response.")
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim().orEmpty()
                if (!trimmed.startsWith("data:")) continue
                val payload = trimmed.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                val ev = JSONObject(payload)
                when (ev.optString("type")) {
                    "status" -> onStatus(ev.optString("stage"), ev.optString("message"))
                    "thought" -> onThought(ev.optString("text"))
                    "error" -> throw IllegalStateException(ev.optString("message", "Generation failed."))
                    "done" -> {
                        val resObj = ev.getJSONObject("result")
                        val rawFiles = resObj.optJSONArray("files") ?: JSONArray()
                        val files = buildList {
                            for (i in 0 until rawFiles.length()) {
                                val f = rawFiles.getJSONObject(i)
                                add(
                                    StudioFileItem(
                                        id = "gen_${System.currentTimeMillis()}_$i",
                                        path = f.optString("path"),
                                        content = f.optString("content")
                                    )
                                )
                            }
                        }
                        val compJson = ev.optJSONObject("compileResult")
                        finalResult = AiGeneratedProjectResult(
                            projectName = resObj.optString("projectName", projectName),
                            summary = resObj.optString("summary"),
                            deploymentNotes = resObj.optString("deploymentNotes"),
                            files = files,
                            compileResult = compJson?.let(::parseCompileJson),
                            readyToDeploy = ev.optBoolean("readyToDeploy", false)
                        )
                    }
                }
            }
        }

        finalResult ?: throw IllegalStateException("AI generation stream ended before delivering files.")
    }

    suspend fun streamDebugFile(
        baseUrl: String,
        idToken: String,
        aiConfig: AiEngineConfig,
        filePath: String,
        code: String,
        compilerErrors: String,
        projectContext: String,
        onStatus: (String) -> Unit
    ): AiDebugReportResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("filePath", filePath)
            put("code", code)
            put("compilerErrors", compilerErrors)
            put("projectContext", projectContext)
            putAiConfig(aiConfig)
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/ai/debug/stream")
            .withAuthHeaders(idToken, aiConfig)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        var reportOut: AiDebugReportResult? = null

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string().orEmpty()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "AI Debugger failed (HTTP ${resp.code}).")
            }
            val reader = BufferedReader(InputStreamReader(resp.body!!.byteStream(), Charsets.UTF_8))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim().orEmpty()
                if (!trimmed.startsWith("data:")) continue
                val payload = trimmed.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                val ev = JSONObject(payload)
                when (ev.optString("type")) {
                    "status" -> onStatus(ev.optString("message"))
                    "error" -> throw IllegalStateException(ev.optString("message", "AI Debug error."))
                    "done" -> {
                        val rep = ev.getJSONObject("report")
                        val issuesArr = rep.optJSONArray("issues") ?: JSONArray()
                        val issues = buildList {
                            for (i in 0 until issuesArr.length()) {
                                val it = issuesArr.getJSONObject(i)
                                add(
                                    AiDebugIssueItem(
                                        severity = it.optString("severity", "warning"),
                                        title = it.optString("title"),
                                        explanation = it.optString("explanation"),
                                        line = if (it.isNull("line")) null else it.optInt("line")
                                    )
                                )
                            }
                        }
                        reportOut = AiDebugReportResult(
                            summary = rep.optString("summary"),
                            fixedCode = rep.optString("fixedCode"),
                            hasChanges = rep.optBoolean("hasChanges", false),
                            issues = issues
                        )
                    }
                }
            }
        }
        reportOut ?: throw IllegalStateException("AI Debugger finished without a report.")
    }

    suspend fun optimizeGas(
        baseUrl: String,
        idToken: String,
        aiConfig: AiEngineConfig,
        filePath: String,
        code: String,
        targetNetwork: String,
        bytecodeSizeBytes: Int?,
        estimatedDeployGas: String?
    ): AiGasOptimizationResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("filePath", filePath)
            put("code", code)
            put("targetNetwork", targetNetwork)
            if (bytecodeSizeBytes != null) put("bytecodeSizeBytes", bytecodeSizeBytes)
            if (estimatedDeployGas != null) put("estimatedDeployGas", estimatedDeployGas)
            put("optimizerRuns", 200)
            putAiConfig(aiConfig)
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/ai/optimize-gas")
            .withAuthHeaders(idToken, aiConfig)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "Gas optimization failed (HTTP ${resp.code}).")
            }
            val json = JSONObject(raw)
            val tipsArr = json.optJSONArray("tips") ?: JSONArray()
            val tips = buildList {
                for (i in 0 until tipsArr.length()) {
                    val t = tipsArr.getJSONObject(i)
                    add(
                        AiGasOptTipItem(
                            title = t.optString("title"),
                            estimatedSavingsGas = t.optString("estimatedSavingsGas"),
                            explanation = t.optString("explanation")
                        )
                    )
                }
            }
            AiGasOptimizationResult(
                summary = json.optString("summary"),
                estimatedSavingsPercent = json.optString("estimatedSavingsPercent"),
                recommendedOptimizerRuns = json.optInt("recommendedOptimizerRuns", 200),
                recommendedEvmVersion = json.optString("recommendedEvmVersion", "cancun"),
                optimizedCode = json.optString("optimizedCode"),
                hasCodeChanges = json.optBoolean("hasCodeChanges", false),
                tips = tips
            )
        }
    }

    suspend fun streamGenerateDapp(
        baseUrl: String,
        idToken: String,
        aiConfig: AiEngineConfig,
        contractName: String,
        contractAddress: String,
        abiJson: String,
        sourceCode: String,
        networkId: String,
        prompt: String,
        theme: String = "dark",
        archetype: String = "auto",
        onStatus: (String) -> Unit
    ): AiGeneratedDappResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("contractName", contractName)
            put("contractAddress", contractAddress)
            put("abi", JSONArray(abiJson.ifBlank { "[]" }))
            put("sourceCode", sourceCode)
            put("networkId", networkId)
            put("stack", "html-ethers")
            put("theme", theme)
            put("archetype", archetype)
            put("prompt", prompt)
            putAiConfig(aiConfig)
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/ai/generate-dapp/stream")
            .withAuthHeaders(idToken, aiConfig)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        var dappOut: AiGeneratedDappResult? = null

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val raw = resp.body?.string().orEmpty()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "dApp AI generation failed (HTTP ${resp.code}).")
            }
            val reader = BufferedReader(InputStreamReader(resp.body!!.byteStream(), Charsets.UTF_8))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim().orEmpty()
                if (!trimmed.startsWith("data:")) continue
                val payload = trimmed.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                val ev = JSONObject(payload)
                when (ev.optString("type")) {
                    "status" -> onStatus(ev.optString("message"))
                    "error" -> throw IllegalStateException(ev.optString("message", "dApp AI failed."))
                    "done" -> {
                        val r = ev.getJSONObject("result")
                        val rawFiles = r.optJSONArray("files") ?: JSONArray()
                        val files = buildList {
                            for (i in 0 until rawFiles.length()) {
                                val f = rawFiles.getJSONObject(i)
                                add(
                                    StudioFileItem(
                                        id = "dapp_${System.currentTimeMillis()}_$i",
                                        path = f.optString("path"),
                                        content = f.optString("content")
                                    )
                                )
                            }
                        }
                        dappOut = AiGeneratedDappResult(
                            dappTitle = r.optString("dappTitle", contractName),
                            summary = r.optString("summary"),
                            previewHtml = r.optString("previewHtml"),
                            files = files
                        )
                    }
                }
            }
        }
        dappOut ?: throw IllegalStateException("dApp AI stream ended without preview HTML.")
    }

    suspend fun inspectWalletWithAi(
        baseUrl: String,
        idToken: String,
        aiConfig: AiEngineConfig,
        publicAddress: String,
        balancesJsonArray: JSONArray,
        deployedCount: Int,
        question: String?
    ): AiWalletInspection = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("address", publicAddress)
            put("deployedCount", deployedCount)
            if (!question.isNullOrBlank()) put("question", question)
            put("balances", balancesJsonArray)
            putAiConfig(aiConfig)
        }

        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/ai/wallet-inspect")
            .withAuthHeaders(idToken, aiConfig)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(errMsg?.ifBlank { null } ?: "AI wallet inspection failed (HTTP ${resp.code}).")
            }
            val json = JSONObject(raw)
            val estList = mutableListOf<AiDeploymentEstimate>()
            val estArray = json.optJSONArray("deploymentEstimates") ?: JSONArray()
            for (i in 0 until estArray.length()) {
                val obj = estArray.getJSONObject(i)
                estList.add(
                    AiDeploymentEstimate(
                        networkName = obj.optString("networkName"),
                        estimatedDeployCost = obj.optString("estimatedDeployCost"),
                        canDeployNow = obj.optBoolean("canDeployNow", false),
                        note = obj.optString("note")
                    )
                )
            }
            val recs = mutableListOf<String>()
            val recsArray = json.optJSONArray("recommendations") ?: JSONArray()
            for (i in 0 until recsArray.length()) recs.add(recsArray.optString(i))

            val checklist = mutableListOf<String>()
            val secArray = json.optJSONArray("securityChecklist") ?: JSONArray()
            for (i in 0 until secArray.length()) checklist.add(secArray.optString(i))

            AiWalletInspection(
                summary = json.optString("summary"),
                readinessAssessment = json.optString("readinessAssessment"),
                deploymentEstimates = estList,
                recommendations = recs,
                securityChecklist = checklist
            )
        }
    }
}
