package com.solforge.studio.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.solforge.studio.audio.AudioKeepAliveService

private data class AudioBrowserTab(
    val id: String,
    val label: String,
    val profileName: String,
    val url: String,
    val isSoundCloud: Boolean = false
)

@Composable
fun AudioBrowserScreen(visible: Boolean = true) {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("audio_browser", Context.MODE_PRIVATE)
    }
    val multiProfileSupported = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }
    var sunoTabCount by remember {
        mutableIntStateOf(preferences.getInt("suno_tab_count", 1).coerceAtLeast(1))
    }
    val tabs = remember(sunoTabCount) {
        listOf(
            AudioBrowserTab(
                id = "soundcloud",
                label = "SoundCloud",
                profileName = "soundcloud-main",
                url = "https://m.soundcloud.com/cvzwk",
                isSoundCloud = true
            )
        ) + (1..sunoTabCount).map { index ->
            AudioBrowserTab(
                id = "suno-$index",
                label = "Suno $index",
                profileName = "suno-profile-$index",
                url = "https://suno.com"
            )
        }
    }
    var selectedTabId by rememberSaveable { mutableStateOf("soundcloud") }
    val selectedTab = tabs.firstOrNull { it.id == selectedTabId } ?: tabs.first()
    var accountTabId by rememberSaveable { mutableStateOf<String?>(null) }
    val showingGoogleAccount = accountTabId == selectedTab.id
    val selectedUrl = if (showingGoogleAccount) {
        "https://accounts.google.com/"
    } else {
        selectedTab.url
    }
    var keepAliveEnabled by remember { mutableStateOf(AudioKeepAliveService.isRunning) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val activeWebView = webView.takeIf { selectedTab.isSoundCloud || multiProfileSupported }
    var notificationError by remember { mutableStateOf<String?>(null) }

    val startBackgroundService = {
        ContextCompat.startForegroundService(
            context,
            Intent(context, AudioKeepAliveService::class.java)
        )
        keepAliveEnabled = true
        notificationError = null
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startBackgroundService()
        else notificationError = "Allow notifications to show the background playback stop control."
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                keepAliveEnabled = AudioKeepAliveService.isRunning
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (visible) 1f else 0f }
            .background(DarkBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelBg)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Headphones, contentDescription = null, tint = SoftBlue)
            Spacer(Modifier.width(8.dp))
            Text(
                text = selectedTab.label,
                color = TextPrimary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { activeWebView?.takeIf { it.canGoBack() }?.goBack() },
                enabled = activeWebView?.canGoBack() == true
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Go back", tint = TextMuted)
            }
            IconButton(onClick = { activeWebView?.reload() }, enabled = activeWebView != null) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = TextMuted)
            }
            OutlinedButton(
                enabled = selectedTab.isSoundCloud || multiProfileSupported,
                onClick = {
                    accountTabId = if (showingGoogleAccount) null else selectedTab.id
                }
            ) {
                Icon(
                    Icons.Default.ManageAccounts,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (showingGoogleAccount) "Site" else "Google account")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                FilterChip(
                    selected = selectedTab.id == tab.id,
                    onClick = { selectedTabId = tab.id },
                    label = { Text(tab.label, fontSize = 11.sp) }
                )
            }
            IconButton(
                onClick = {
                    sunoTabCount += 1
                    preferences.edit().putInt("suno_tab_count", sunoTabCount).apply()
                    selectedTabId = "suno-$sunoTabCount"
                },
                enabled = multiProfileSupported
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add isolated Suno tab", tint = SoftBlue)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (multiProfileSupported) "Separate site sessions"
                    else "Update Android System WebView for isolated Suno sessions",
                    color = if (multiProfileSupported) GreenOk else AmberWarn,
                    fontSize = 11.sp
                )
                Text(
                    if (multiProfileSupported) {
                        "Each tab has its own cookies. Android may stop background apps; Google can restrict embedded sign-in."
                    } else {
                        "Suno tabs need WebView profile support. Android may stop background apps."
                    },
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
            if (keepAliveEnabled) {
                OutlinedButton(
                    onClick = {
                        context.stopService(Intent(context, AudioKeepAliveService::class.java))
                        keepAliveEnabled = false
                    }
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            } else {
                Button(
                    onClick = {
                        if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            startBackgroundService()
                        }
                    }
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Keep playing")
                }
            }
        }
        notificationError?.let {
            Text(
                text = it,
                color = AmberWarn,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp)
        ) {
            key("soundcloud-webview") {
                AudioSiteWebView(
                    profileName = if (multiProfileSupported) "soundcloud-main" else Profile.DEFAULT_PROFILE_NAME,
                    url = if (selectedTab.isSoundCloud) selectedUrl else "https://m.soundcloud.com/cvzwk",
                    visible = selectedTab.isSoundCloud,
                    profileApiSupported = multiProfileSupported,
                    onViewCreated = { webView = it },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (!selectedTab.isSoundCloud) {
                if (multiProfileSupported) {
                    key(selectedTab.id) {
                        AudioSiteWebView(
                            profileName = selectedTab.profileName,
                            url = selectedUrl,
                            visible = true,
                            profileApiSupported = true,
                            onViewCreated = { webView = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    ProfileSupportMessage()
                }
            }
        }
    }
}

@Composable
private fun AudioSiteWebView(
    profileName: String,
    url: String,
    visible: Boolean,
    profileApiSupported: Boolean,
    onViewCreated: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            WebView(viewContext).apply {
                if (profileApiSupported) {
                    ProfileStore.getInstance().getOrCreateProfile(profileName)
                    WebViewCompat.setProfile(this, profileName)
                    WebViewCompat.getProfile(this).cookieManager.setAcceptCookie(true)
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.safeBrowsingEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = true
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase()
                        return scheme != "https" && scheme != "http"
                    }
                }
                visibility = if (visible) View.VISIBLE else View.INVISIBLE
                tag = url
                onViewCreated(this)
                loadUrl(url)
            }
        },
        update = { view ->
            view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
            if (view.tag != url) {
                view.tag = url
                view.loadUrl(url)
            }
            if (visible) onViewCreated(view)
        },
        onRelease = { view ->
            view.stopLoading()
            view.destroy()
        }
    )
}

@Composable
private fun ProfileSupportMessage() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .background(CardBg, RoundedCornerShape(12.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Isolated Suno sessions aren't available on this WebView version.", color = TextPrimary)
            Text(
                "Update Android System WebView or Chrome, then reopen SolForge. The app won't fall back to shared cookies.",
                color = TextMuted,
                fontSize = 12.sp
            )
        }
    }
}
