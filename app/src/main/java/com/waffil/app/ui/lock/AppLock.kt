package com.waffil.app.ui.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Muted

/** Fingerprint / face, or the device PIN, pattern or password as a fallback. Works on every API level. */
private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** Time in the background after which the app asks to unlock again. */
const val RELOCK_AFTER_MS = 60_000L

object AppLock {
    /** False when the device has no screen lock, so the app could never be unlocked. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(activity: FragmentActivity, subtitle: String, onSuccess: () -> Unit, onError: (String) -> Unit = {}) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errString.toString())
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Waffil")
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }
}

/** Should the app lock on returning? [backgroundedAt] is 0 on a cold start. */
fun shouldRelock(backgroundedAt: Long, now: Long): Boolean =
    backgroundedAt > 0L && now - backgroundedAt >= RELOCK_AFTER_MS

@Composable
fun LockScreen(activity: FragmentActivity, onUnlocked: () -> Unit) {
    fun prompt() = AppLock.authenticate(activity, "Use your fingerprint or screen lock", onSuccess = onUnlocked)
    LaunchedEffect(Unit) { prompt() }
    // Back leaves the app instead of navigating the hidden screens.
    BackHandler { activity.moveTaskToBack(true) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Canvas)
            // Swallow touches so nothing under the lock screen can be tapped.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = Green, modifier = Modifier.size(48.dp))
        Text("Waffil is locked", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Unlock to see your library.", color = Muted, fontSize = 13.sp)
        Button(onClick = { prompt() }) { Text("Unlock") }
    }
}
