package com.alphaved.dailymicrojournal.ui

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.Pin
import com.alphaved.dailymicrojournal.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The PIN is asked when the app is opened, not on coming back to it. This lives as long as the activity,
 * so only a fresh start is locked: after the app was swiped away, or Android closed it.
 */
class LockViewModel : ViewModel() {
    var unlocked by mutableStateOf(false)
}

/** One of [BiometricManager]'s answers: ready, nothing saved on the phone yet, or no sensor to use. */
fun biometricStatus(context: Context) =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)

fun canUseBiometrics(context: Context) = biometricStatus(context) == BiometricManager.BIOMETRIC_SUCCESS

/** Asks for a fingerprint or face. [onSuccess] only runs if the phone recognises it. */
fun showBiometricPrompt(
    activity: FragmentActivity,
    title: String = "Verify using fingerprint",
    onSuccess: () -> Unit,
) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        // No subtitle: some phones, Samsung among them, add "Scan your fingerprint." themselves.
        .setTitle(title)
        .setNegativeButtonText("Cancel")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
}

private const val MinPin = 4
private const val MaxPin = 8

/** The PIN's boxes above the app's own number pad, so that no keyboard app sees the digits. */
@Composable
fun LockScreen(settings: Settings, lock: LockViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as JournalApp
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var failures by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val biometric = settings.biometric && canUseBiometrics(context)
    val prompt = { showBiometricPrompt(context as FragmentActivity) { lock.unlocked = true } }
    // Not known for a PIN set by an older version. Then a key says that the PIN is complete.
    val length = settings.pinLength

    // Asked once each time the app comes to the front, and only then: a prompt asked for while the
    // app is not in front is refused and never shown.
    var asked by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) { onStopOrDispose { asked = false } }
    LifecycleResumeEffect(biometric) {
        if (biometric && !asked) {
            asked = true
            prompt()
        }
        onPauseOrDispose {}
    }

    fun submit() {
        if (busy || pin.length < MinPin) return
        busy = true
        scope.launch {
            val entered = pin
            val ok = withContext(Dispatchers.Default) { Pin.matches(entered, settings.pinHash!!) }
            if (ok) {
                if (length == null) app.scope.launch { app.settings.setPinLength(entered.length) }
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

    fun type(digit: Char) {
        if (busy || pin.length >= (length ?: MaxPin)) return
        pin += digit
        message = ""
        if (pin.length == length) submit()
    }

    @Composable
    fun Entry() {
        Text("Enter your Moment PIN", style = MaterialTheme.typography.titleMedium)
        PinBoxes(pin.length, length ?: maxOf(MinPin, pin.length))
        Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
    }

    @Composable
    fun Keys() {
        if (biometric) {
            TextButton(onClick = { prompt() }) {
                Text(
                    "Use fingerprint",
                    color = accent().strong,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Keypad(
            onDigit = ::type,
            onDelete = { if (!busy) pin = pin.dropLast(1) },
            onDone = if (length == null) ::submit else null,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (maxWidth > maxHeight) {
            // Side by side on a turned phone, where one column would not fit.
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { Entry() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Keys() }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier.weight(1f).padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { Entry() }
                Keys()
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** A box for each digit, with a dot once it is typed. The digits themselves are never shown. */
@Composable
private fun PinBoxes(typed: Int, count: Int) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$typed of $count digits typed" },
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            val next = index == typed
            Box(
                Modifier
                    // As wide as there is room for, up to the usual size; eight boxes are narrower.
                    .weight(1f, fill = false)
                    .widthIn(max = 56.dp)
                    .aspectRatio(1f)
                    .background(colors.surfaceContainerLow, shape)
                    .border(if (next) 2.dp else 1.dp, if (next) colors.onSurface else colors.outlineVariant, shape),
                contentAlignment = Alignment.Center,
            ) {
                if (index < typed) Box(Modifier.size(12.dp).background(colors.onSurface, CircleShape))
            }
        }
    }
}

/** [onDone] is only given when the screen cannot tell by itself that the PIN is complete. */
@Composable
private fun Keypad(onDigit: (Char) -> Unit, onDelete: () -> Unit, onDone: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        @Composable
        fun RowScope.Digit(digit: Char) = Key({ onDigit(digit) }) {
            Text(digit.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
        listOf("123", "456", "789").forEach { digits ->
            Row { digits.forEach { Digit(it) } }
        }
        Row {
            if (onDone == null) Spacer(Modifier.weight(1f))
            else Key(onDone) { Icon(Icons.Filled.Check, contentDescription = "Unlock") }
            Digit('0')
            Key(onDelete) { Icon(painterResource(R.drawable.ic_backspace), contentDescription = "Delete") }
        }
    }
}

@Composable
private fun RowScope.Key(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .height(68.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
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
