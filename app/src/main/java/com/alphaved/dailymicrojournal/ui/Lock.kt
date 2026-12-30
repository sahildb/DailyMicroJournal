package com.alphaved.dailymicrojournal.ui

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import com.alphaved.dailymicrojournal.data.Pin
import com.alphaved.dailymicrojournal.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kept in a ViewModel so rotating the screen does not lock the app again. */
class LockViewModel : ViewModel() {
    var unlocked by mutableStateOf(false)
    private var stoppedAt: Long? = null
    private var externalScreen = false

    /** Call before opening the photo picker or a permission dialog, so returning does not lock. */
    fun expectExternalScreen() {
        externalScreen = true
    }

    /**
     * Call once a permission dialog has answered. It may never have taken the app off the screen,
     * and then leaving later must still lock.
     */
    fun externalScreenDone() {
        externalScreen = false
    }

    /** Locks on leaving, so nothing private is on screen when the app comes back. */
    fun onLeave() {
        stoppedAt = SystemClock.elapsedRealtime()
        if (!externalScreen) unlocked = false
    }

    fun onReturn() {
        val away = stoppedAt?.let { SystemClock.elapsedRealtime() - it } ?: return
        if (away > 2 * 60_000) unlocked = false
        externalScreen = false
        stoppedAt = null
    }
}

fun canUseBiometrics(context: Context) =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS

private fun showBiometricPrompt(activity: FragmentActivity, onSuccess: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Moment")
        .setNegativeButtonText("Use PIN")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
}

@Composable
fun LockScreen(settings: Settings, lock: LockViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var failures by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val biometric = settings.biometric && canUseBiometrics(context)
    val prompt = { showBiometricPrompt(context as FragmentActivity) { lock.unlocked = true } }

    LaunchedEffect(Unit) { if (biometric) prompt() }

    fun submit() {
        if (busy || pin.length < 4) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { Pin.matches(pin, settings.pinHash!!) }
            if (ok) {
                lock.unlocked = true
            } else {
                pin = ""
                failures++
                // Slows down guessing.
                if (failures >= 5) {
                    message = "Too many attempts. Wait 30 seconds."
                    delay(30_000)
                }
                message = "Wrong PIN"
            }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxSize().imePadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Moment is locked", style = MaterialTheme.typography.headlineSmall)
        PinField(pin, "PIN", { pin = it }, ::submit)
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
        Button(onClick = ::submit, enabled = !busy && pin.length >= 4) { Text("Unlock") }
        if (biometric) TextButton(onClick = { prompt() }) { Text("Use fingerprint") }
    }
}

@Composable
fun PinField(value: String, label: String, onChange: (String) -> Unit, onDone: () -> Unit = {}) {
    OutlinedTextField(
        value = value,
        onValueChange = { new -> if (new.length <= 8 && new.all(Char::isDigit)) onChange(new) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}
