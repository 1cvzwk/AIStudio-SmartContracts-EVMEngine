package com.solforge.studio.web3

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.solforge.studio.network.EvmNetworks
import com.solforge.studio.network.EvmRpcClient
import com.solforge.studio.network.NetworkId
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared protected WebView rendering either live Web3 URLs or AI-generated dApp HTML.
 * Injects a MetaMask-compatible EIP-1193 + EIP-6963 window.ethereum bridge wired
 * directly to the on-device Android wallet.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DappWeb3View(
    walletAddress: String?,
    unlockedPrivateKey: String?,
    networkId: NetworkId,
    url: String? = null,
    htmlContent: String? = null,
    heightDp: Int = 340,
    onRequestBiometricSign: (promptLabel: String, onApproved: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingBridgePrompt by remember { mutableStateOf<Triple<String, String, JSONArray>?>(null) }

    val activeNet = EvmNetworks.byId(networkId)

    val injectBridgeJs = remember(walletAddress, activeNet.chainId) {
        val addrJs = walletAddress?.let { "\"$it\"" } ?: "null"
        val chainHex = "0x" + activeNet.chainId.toString(16)
        """
        (function() {
          if (window.__solforgeBridgeInstalled) return;
          window.__solforgeBridgeInstalled = true;
          var pending = {};
          var seq = 0;
          var listeners = {};
          window.__solforgeResolve = function(id, resJson, errMsg) {
            var p = pending[id];
            if (!p) return;
            delete pending[id];
            if (errMsg) p.reject(new Error(errMsg));
            else p.resolve(resJson ? JSON.parse(resJson) : null);
          };
          var provider = {
            isMetaMask: true,
            isSolForge: true,
            selectedAddress: $addrJs,
            chainId: "$chainHex",
            networkVersion: "${activeNet.chainId}",
            isConnected: function() { return true; },
            enable: function() { return provider.request({ method: "eth_requestAccounts" }); },
            request: function(args) {
              return new Promise(function(resolve, reject) {
                var id = "sf-" + (++seq);
                pending[id] = { resolve: resolve, reject: reject };
                window.SolForgeAndroidBridge.postRpc(id, args.method, JSON.stringify(args.params || []));
              });
            },
            on: function(ev, fn) { (listeners[ev] = listeners[ev] || []).push(fn); },
            removeListener: function(ev, fn) {
              if (listeners[ev]) listeners[ev] = listeners[ev].filter(function(f) { return f !== fn; });
            }
          };
          window.ethereum = provider;
          window.dispatchEvent(new CustomEvent("eip6963:announceProvider", {
            detail: { info: { uuid: "solforge-android", name: "SolForge Studio", rdns: "app.solforge.studio" }, provider: provider }
          }));
        })();
        """.trimIndent()
    }

    LaunchedEffect(htmlContent, url) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!htmlContent.isNullOrBlank()) {
            wv.loadDataWithBaseURL("https://solforge.local/", htmlContent, "text/html", "UTF-8", null)
        } else if (!url.isNullOrBlank()) {
            wv.loadUrl(url)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF090C10))
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun postRpc(id: String, method: String, paramsJson: String) {
                                val params = runCatching { JSONArray(paramsJson) }.getOrDefault(JSONArray())
                                when (method) {
                                    "eth_chainId" -> {
                                        val hex = "\"0x" + activeNet.chainId.toString(16) + "\""
                                        post { evaluateJavascript("window.__solforgeResolve('$id', '$hex', null)", null) }
                                    }
                                    "eth_accounts", "eth_requestAccounts" -> {
                                        val res = if (walletAddress != null) "[\"$walletAddress\"]" else "[]"
                                        post { evaluateJavascript("window.__solforgeResolve('$id', '$res', null)", null) }
                                    }
                                    else -> {
                                        pendingBridgePrompt = Triple(id, method, params)
                                    }
                                }
                            }
                        },
                        "SolForgeAndroidBridge"
                    )
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            view?.evaluateJavascript(injectBridgeJs, null)
                        }
                    }
                    if (!htmlContent.isNullOrBlank()) {
                        loadDataWithBaseURL("https://solforge.local/", htmlContent, "text/html", "UTF-8", null)
                    } else if (!url.isNullOrBlank()) {
                        loadUrl(url)
                    }
                    webViewRef = this
                }
            }
        )

        if (pendingBridgePrompt != null) {
            val (reqId, reqMethod, reqParams) = pendingBridgePrompt!!
            AlertDialog(
                onDismissRequest = {
                    webViewRef?.evaluateJavascript("window.__solforgeResolve('$reqId', null, 'User rejected')", null)
                    pendingBridgePrompt = null
                },
                title = { Text("Confirm Web3 Request: $reqMethod") },
                text = { Text(reqParams.toString(2).take(400), fontSize = 11.sp) },
                confirmButton = {
                    Button(onClick = {
                        onRequestBiometricSign("Approve $reqMethod") {
                            scope.launch {
                                val pk = unlockedPrivateKey
                                if (pk.isNullOrBlank()) {
                                    webViewRef?.evaluateJavascript("window.__solforgeResolve('$reqId', null, 'Wallet is locked')", null)
                                } else if (reqMethod == "personal_sign") {
                                    val sig = EvmRpcClient.signPersonalMessage(pk, reqParams.optString(0))
                                    webViewRef?.evaluateJavascript("window.__solforgeResolve('$reqId', '\"$sig\"', null)", null)
                                } else if (reqMethod == "eth_sendTransaction") {
                                    val tx = reqParams.optJSONObject(0) ?: JSONObject()
                                    val res = EvmRpcClient.sendNativeTransfer(
                                        network = activeNet,
                                        privateKey = pk,
                                        toAddress = tx.optString("to"),
                                        amountEth = "0",
                                        calldataHex = tx.optString("data")
                                    )
                                    webViewRef?.evaluateJavascript("window.__solforgeResolve('$reqId', '\"${res.txHash}\"', null)", null)
                                }
                                pendingBridgePrompt = null
                            }
                        }
                    }) {
                        Text("Approve & Sign")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = {
                        webViewRef?.evaluateJavascript("window.__solforgeResolve('$reqId', null, 'User rejected')", null)
                        pendingBridgePrompt = null
                    }) {
                        Text("Reject")
                    }
                }
            )
        }
    }
}
