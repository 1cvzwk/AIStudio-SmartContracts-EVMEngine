package com.solforge.studio.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.web3j.crypto.Credentials
import org.web3j.crypto.Hash
import org.web3j.crypto.RawTransaction
import org.web3j.crypto.Sign
import org.web3j.crypto.TransactionEncoder
import org.web3j.crypto.WalletUtils
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.protocol.http.HttpService
import org.web3j.rlp.RlpEncoder
import org.web3j.rlp.RlpList
import org.web3j.rlp.RlpString
import org.web3j.utils.Convert
import org.web3j.utils.Numeric
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.concurrent.TimeUnit

data class NetworkBalanceInfo(
    val network: EvmNetworkConfig,
    val balanceWei: BigInteger,
    val balanceFormatted: String,
    val nonce: BigInteger,
    val gasPriceGwei: String,
    val error: String? = null
)

data class RecipientInspection(
    val isContract: Boolean,
    val codeSizeBytes: Int,
    val explorerUrl: String
)

data class TransferResult(
    val txHash: String,
    val explorerUrl: String
)

data class DeployedContractResult(
    val contractAddress: String,
    val txHash: String,
    val explorerUrl: String,
    val gasLimitUsed: String
)

object EvmRpcClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private suspend fun <T> withFailoverWeb3j(
        network: EvmNetworkConfig,
        block: (Web3j) -> T
    ): T = withContext(Dispatchers.IO) {
        var lastErr: Throwable? = null
        for (url in network.rpcUrls) {
            try {
                val web3 = Web3j.build(HttpService(url, httpClient, false))
                return@withContext block(web3)
            } catch (t: Throwable) {
                lastErr = t
            }
        }
        throw lastErr ?: IllegalStateException("Unable to reach ${network.name} public RPC.")
    }

    suspend fun fetchAllBalances(address: String): List<NetworkBalanceInfo> = coroutineScope {
        EvmNetworks.all.map { net ->
            async { fetchNetworkBalance(net, address) }
        }.awaitAll()
    }

    suspend fun fetchNetworkBalance(
        network: EvmNetworkConfig,
        address: String
    ): NetworkBalanceInfo = try {
        withFailoverWeb3j(network) { web3 ->
            val bal = web3.ethGetBalance(address, DefaultBlockParameterName.LATEST).send().balance
            val nonce = web3.ethGetTransactionCount(address, DefaultBlockParameterName.LATEST).send().transactionCount
            val gasWei = web3.ethGasPrice().send().gasPrice
            val ethDecimal = Convert.fromWei(BigDecimal(bal), Convert.Unit.ETHER)
                .setScale(6, RoundingMode.DOWN)
                .toPlainString()
            val gweiStr = if (gasWei > BigInteger.ZERO) {
                Convert.fromWei(BigDecimal(gasWei), Convert.Unit.GWEI)
                    .setScale(2, RoundingMode.HALF_UP)
                    .toPlainString()
            } else {
                network.typicalGwei
            }
            NetworkBalanceInfo(
                network = network,
                balanceWei = bal,
                balanceFormatted = ethDecimal,
                nonce = nonce,
                gasPriceGwei = gweiStr
            )
        }
    } catch (t: Throwable) {
        NetworkBalanceInfo(
            network = network,
            balanceWei = BigInteger.ZERO,
            balanceFormatted = "0.000000",
            nonce = BigInteger.ZERO,
            gasPriceGwei = network.typicalGwei,
            error = t.message ?: "RPC unavailable"
        )
    }

    suspend fun inspectRecipientAddress(
        network: EvmNetworkConfig,
        address: String
    ): RecipientInspection? {
        val cleaned = address.trim()
        if (!WalletUtils.isValidAddress(cleaned)) return null
        return withFailoverWeb3j(network) { web3 ->
            val code = web3.ethGetCode(cleaned, DefaultBlockParameterName.LATEST).send().code ?: "0x"
            val normalized = code.trim().lowercase()
            val isContract = normalized.startsWith("0x") && normalized.length > 2 && !Regex("^0x0+$").matches(normalized)
            RecipientInspection(
                isContract = isContract,
                codeSizeBytes = if (isContract) (normalized.length - 2) / 2 else 0,
                explorerUrl = "${network.explorerBaseUrl}/address/$cleaned"
            )
        }
    }

    private fun computeCreateAddress(deployerAddress: String, nonce: BigInteger): String {
        val addrBytes = Numeric.hexStringToByteArray(deployerAddress)
        val encoded = RlpEncoder.encode(
            RlpList(
                RlpString.create(addrBytes),
                RlpString.create(nonce)
            )
        )
        val hash = Hash.sha3(encoded)
        return "0x" + Numeric.toHexStringNoPrefix(hash).takeLast(40)
    }

    suspend fun deployCompiledContract(
        network: EvmNetworkConfig,
        privateKey: String,
        bytecodeHex: String
    ): DeployedContractResult = withFailoverWeb3j(network) { web3 ->
        val cleanBytecode = if (bytecodeHex.startsWith("0x")) bytecodeHex else "0x$bytecodeHex"
        require(cleanBytecode.length > 2) { "Contract bytecode is empty." }

        val credentials = Credentials.create(privateKey)
        val nonce = web3.ethGetTransactionCount(credentials.address, DefaultBlockParameterName.PENDING)
            .send().transactionCount
        val gasPrice = web3.ethGasPrice().send().gasPrice

        val estTx = Transaction.createContractTransaction(
            credentials.address,
            nonce,
            gasPrice,
            cleanBytecode
        )
        val estResp = web3.ethEstimateGas(estTx).send()
        val gasLimit = if (!estResp.hasError() && estResp.amountUsed > BigInteger.ZERO) {
            estResp.amountUsed.multiply(BigInteger.valueOf(12)).divide(BigInteger.TEN)
        } else {
            BigInteger.valueOf(2_500_000L)
        }

        val rawTx = RawTransaction.createContractTransaction(
            nonce,
            gasPrice,
            gasLimit,
            BigInteger.ZERO,
            cleanBytecode
        )
        val signedBytes = TransactionEncoder.signMessage(rawTx, network.chainId, credentials)
        val sendResp = web3.ethSendRawTransaction(Numeric.toHexString(signedBytes)).send()
        if (sendResp.hasError()) {
            throw IllegalStateException(sendResp.error.message)
        }
        val txHash = sendResp.transactionHash
            ?: throw IllegalStateException("Deployment broadcast returned empty transaction hash.")
        val predictedAddr = computeCreateAddress(credentials.address, nonce)

        DeployedContractResult(
            contractAddress = predictedAddr,
            txHash = txHash,
            explorerUrl = "${network.explorerBaseUrl}/tx/$txHash",
            gasLimitUsed = gasLimit.toString()
        )
    }

    suspend fun sendNativeTransfer(
        network: EvmNetworkConfig,
        privateKey: String,
        toAddress: String,
        amountEth: String,
        calldataHex: String = "",
        gasLimitOverride: String = ""
    ): TransferResult {
        val to = toAddress.trim()
        require(WalletUtils.isValidAddress(to)) { "Enter a valid 0x recipient address." }

        val valueWei = runCatching {
            Convert.toWei(amountEth.trim(), Convert.Unit.ETHER).toBigIntegerExact()
        }.getOrElse {
            throw IllegalArgumentException("Enter a valid ${network.nativeSymbol} amount.")
        }
        require(valueWei >= BigInteger.ZERO) {
            "Amount cannot be negative."
        }

        val cleanData = calldataHex.trim()
        if (cleanData.isNotEmpty()) {
            require(Regex("^0x([a-fA-F0-9]{2})*$").matches(cleanData)) {
                "Calldata must be an even-length hex string starting with 0x."
            }
        }

        val overrideGas: BigInteger? = gasLimitOverride.trim().takeIf { it.isNotEmpty() }?.let { str ->
            val parsed = str.toBigIntegerOrNull()
                ?: throw IllegalArgumentException("Gas limit override must be >= 21000.")
            require(parsed >= BigInteger.valueOf(21_000L)) {
                "Gas limit override must be at least 21000."
            }
            parsed
        }

        val credentials = Credentials.create(privateKey)

        return withFailoverWeb3j(network) { web3 ->
            val balanceWei = web3.ethGetBalance(credentials.address, DefaultBlockParameterName.LATEST)
                .send().balance
            require(balanceWei >= valueWei) {
                val balFmt = Convert.fromWei(BigDecimal(balanceWei), Convert.Unit.ETHER)
                    .setScale(6, RoundingMode.DOWN)
                "Insufficient ${network.nativeSymbol} on ${network.name}: balance is $balFmt."
            }

            val nonce = web3.ethGetTransactionCount(credentials.address, DefaultBlockParameterName.PENDING)
                .send().transactionCount
            val gasPrice = web3.ethGasPrice().send().gasPrice

            val effectiveGasLimit = overrideGas ?: run {
                val txForEstimate = Transaction.createFunctionCallTransaction(
                    credentials.address,
                    nonce,
                    gasPrice,
                    null,
                    to,
                    valueWei,
                    cleanData
                )
                val estResponse = web3.ethEstimateGas(txForEstimate).send()
                if (estResponse.hasError()) {
                    if (cleanData.isEmpty()) BigInteger.valueOf(21_000L)
                    else throw IllegalStateException(estResponse.error.message)
                } else {
                    estResponse.amountUsed.multiply(BigInteger.valueOf(12)).divide(BigInteger.TEN)
                }
            }

            val rawTx = RawTransaction.createTransaction(
                nonce,
                gasPrice,
                effectiveGasLimit,
                to,
                valueWei,
                cleanData
            )
            val signedBytes = TransactionEncoder.signMessage(rawTx, network.chainId, credentials)
            val sendResp = web3.ethSendRawTransaction(Numeric.toHexString(signedBytes)).send()
            if (sendResp.hasError()) {
                throw IllegalStateException(sendResp.error.message)
            }
            val txHash = sendResp.transactionHash
                ?: throw IllegalStateException("Broadcast returned empty transaction hash.")

            TransferResult(
                txHash = txHash,
                explorerUrl = "${network.explorerBaseUrl}/tx/$txHash"
            )
        }
    }

    suspend fun importTokenByAddress(
        preferredNetwork: EvmNetworkConfig,
        tokenAddress: String,
        ownerAddress: String
    ): Triple<EvmNetworkConfig, String, String> {
        val cleaned = tokenAddress.trim()
        require(WalletUtils.isValidAddress(cleaned)) { "Enter a valid 0x token contract address." }
        val ordered = listOf(preferredNetwork) + EvmNetworks.all.filter { it.id != preferredNetwork.id }
        for (net in ordered) {
            val found = runCatching {
                withFailoverWeb3j(net) { web3 ->
                    val code = web3.ethGetCode(cleaned, DefaultBlockParameterName.LATEST).send().code ?: "0x"
                    if (code.length <= 2 || Regex("^0x0+$").matches(code.lowercase())) {
                        throw IllegalStateException("No contract")
                    }
                    val paddedOwner = ownerAddress.lowercase().removePrefix("0x").padStart(64, '0')
                    val balCall = web3.ethCall(
                        Transaction.createEthCallTransaction(ownerAddress, cleaned, "0x70a08231$paddedOwner"),
                        DefaultBlockParameterName.LATEST
                    ).send()
                    val hexBal = balCall.value ?: "0x0"
                    val rawBal = Numeric.decodeQuantity(if (hexBal == "0x") "0x0" else hexBal)
                    val formatted = Convert.fromWei(BigDecimal(rawBal), Convert.Unit.ETHER)
                        .setScale(4, RoundingMode.DOWN)
                        .toPlainString()

                    val symCall = web3.ethCall(
                        Transaction.createEthCallTransaction(ownerAddress, cleaned, "0x95d89b41"),
                        DefaultBlockParameterName.LATEST
                    ).send()
                    val symHex = (symCall.value ?: "0x").removePrefix("0x")
                    val asciiSym = runCatching {
                        val bytes = Numeric.hexStringToByteArray(symHex)
                        String(bytes).replace(Regex("[^A-Za-z0-9_$-]"), "").take(12).ifBlank { "TOKEN" }
                    }.getOrDefault("TOKEN")
                    Triple(net, asciiSym, formatted)
                }
            }.getOrNull()
            if (found != null) return found
        }
        throw IllegalArgumentException("No ERC-20 contract found at $cleaned on configured networks.")
    }

    suspend fun signPersonalMessage(privateKey: String, messageHexOrUtf8: String): String =
        withContext(Dispatchers.Default) {
            val credentials = Credentials.create(privateKey)
            val msgBytes = if (messageHexOrUtf8.startsWith("0x")) {
                Numeric.hexStringToByteArray(messageHexOrUtf8)
            } else {
                messageHexOrUtf8.toByteArray(Charsets.UTF_8)
            }
            val sigData = Sign.signPrefixedMessage(msgBytes, credentials.ecKeyPair)
            val combined = ByteArray(65)
            System.arraycopy(sigData.r, 0, combined, 0, 32)
            System.arraycopy(sigData.s, 0, combined, 32, 32)
            System.arraycopy(sigData.v, 0, combined, 64, 1)
            Numeric.toHexString(combined)
        }
}
