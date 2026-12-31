package com.solforge.studio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.solforge.studio.auth.GoogleAuthManager
import com.solforge.studio.security.ScreenShieldManager
import com.solforge.studio.ui.SolForgeStudioApp
import com.solforge.studio.ui.SolForgeStudioViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val viewModel: SolForgeStudioViewModel by viewModels()
    private lateinit var screenShield: ScreenShieldManager
    private lateinit var googleAuth: GoogleAuthManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        screenShield = ScreenShieldManager(this, lifecycleScope)
        googleAuth = GoogleAuthManager(applicationContext)

        screenShield.enforceWindowProtection()
        screenShield.startMonitoring {
            // Immediate re-lock/veil handled via ScreenShieldManager state flow
        }

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onPause(owner: LifecycleOwner) {
                screenShield.onAppBackgrounded()
            }

            override fun onResume(owner: LifecycleOwner) {
                screenShield.onAppForegrounded()
            }
        })

        viewModel.attachDependencies(applicationContext, screenShield, googleAuth)

        lifecycleScope.launch {
            viewModel.ui
                .map { it.biometricPromptSignal }
                .distinctUntilChanged()
                .collect { signal ->
                    if (signal > 0) promptBiometricVerification()
                }
        }

        setContent {
            SolForgeStudioApp(viewModel = viewModel)
        }
    }

    private fun promptBiometricVerification() {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            viewModel.onBiometricAuthResult(true)
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.onBiometricAuthResult(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    viewModel.onBiometricAuthResult(false)
                }

                override fun onAuthenticationFailed() {
                    // User may retry until system cancels
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Verify SolForge Studio Identity")
            .setSubtitle("Authenticate to reveal wallet keys or approve EVM signing")
            .setAllowedAuthenticators(authenticators)
            .build()

        prompt.authenticate(info)
    }

    override fun onDestroy() {
        super.onDestroy()
        screenShield.stopMonitoring()
        googleAuth.release()
    }
}
