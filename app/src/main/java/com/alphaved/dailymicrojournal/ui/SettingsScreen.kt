package com.alphaved.dailymicrojournal.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alphaved.dailymicrojournal.FileTask
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.JournalFiles
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.Settings
import com.alphaved.dailymicrojournal.data.ThemeMode
import com.alphaved.dailymicrojournal.data.isMoment
import com.alphaved.dailymicrojournal.reminder.Reminder
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: Settings,
    lock: LockViewModel,
    files: JournalFiles,
    entries: List<EntryWithDetails>,
    onTheme: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as JournalApp
    var pinDialog by remember { mutableStateOf(false) }
    var securityDialog by remember { mutableStateOf(false) }
    var offerFingerprint by rememberSaveable { mutableStateOf(false) }
    var addFingerprint by rememberSaveable { mutableStateOf(false) }
    var allowAlarms by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<DataAction?>(null) }
    val task by app.fileTask.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    val locked = settings.pinHash != null

    fun setReminder(on: Boolean, minutes: Int = settings.reminderMinutes) {
        app.scope.launch {
            app.settings.setReminder(on, minutes)
            if (on) Reminder.schedule(app, minutes) else Reminder.cancel(app)
        }
        // Android 14 and later do not allow this by themselves.
        if (on && !Reminder.canBeExact(context)) allowAlarms = true
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) setReminder(true)
        else Toast.makeText(context, "Allow notifications in system settings to get reminders", Toast.LENGTH_LONG).show()
    }
    fun comingSoon(what: String) = Toast.makeText(context, "$what is coming soon", Toast.LENGTH_SHORT).show()

    // Only on once the phone has recognised the person, so it is known to work.
    fun turnOnFingerprint() {
        if (canUseBiometrics(context)) {
            showBiometricPrompt(context as FragmentActivity, "Turn on fingerprint unlock") {
                app.scope.launch { app.settings.setBiometric(true) }
            }
        } else {
            securityDialog = false
            addFingerprint = true
        }
    }

    fun choose(action: DataAction) {
        val nothing = when (action) {
            DataAction.PDF -> entries.none { it.isMoment }
            DataAction.BACKUP -> entries.isEmpty()
            DataAction.RESTORE -> false
        }
        if (nothing) app.fileTask.value = FileTask.Done("Nothing to save yet", "Write a memory first.")
        else asking = action
    }

    val time = LocalTime.of(settings.reminderMinutes / 60, settings.reminderMinutes % 60)
    val timeText = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    fun pickTime() {
        TimePickerDialog(
            context,
            { _, hour, minute -> setReminder(settings.reminderOn, hour * 60 + minute) },
            time.hour, time.minute, DateFormat.is24HourFormat(context),
        ).show()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 16.dp)
            .padding(bottom = LocalTabBarSpace.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Settings",
            Modifier.fillMaxWidth(),
            style = heading(MaterialTheme.typography.headlineSmall),
            textAlign = TextAlign.Center,
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = accent.soft,
            border = BorderStroke(1.dp, accent.line),
        ) {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Moment Premium", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Unlimited photos, PDF export & custom themes",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { comingSoon("Premium") },
                    colors = ButtonDefaults.buttonColors(containerColor = accent.strong, contentColor = accent.onStrong),
                ) { Text("Upgrade") }
            }
        }

        Group("Journaling") {
            SettingRow(
                painterResource(R.drawable.ic_settings_reminder),
                "Daily reminder",
                subtitle = if (settings.reminderOn) "$timeText every ${if (time.hour >= 17) "evening" else "day"}" else "Off",
                // The row changes the time; the switch turns the reminder on and off.
                onClick = ::pickTime,
            ) {
                Toggle("Daily reminder", settings.reminderOn) { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        setReminder(on)
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
            SettingRow(painterResource(R.drawable.ic_settings_prompts), "Daily writing prompts") {
                Toggle("Daily writing prompts", settings.prompts) { on -> app.scope.launch { app.settings.setPrompts(on) } }
            }
        }

        Group("Preferences") {
            SettingRow(painterResource(R.drawable.ic_settings_theme), "Theme selection", onClick = onTheme) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(settings.color.label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Chevron()
                }
            }
        }

        Text("Appearance", style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                val label = mode.name.lowercase().replaceFirstChar { it.uppercase() }
                val chosen = settings.theme == mode
                Box(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (chosen) accent.soft else colors.surfaceContainerLow)
                        .border(1.dp, if (chosen) accent.line else colors.outlineVariant, CircleShape)
                        .selectable(selected = chosen, role = Role.RadioButton) {
                            app.scope.launch { app.settings.setTheme(mode) }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = MaterialTheme.typography.labelLarge) }
            }
        }

        Group("Privacy & Security") {
            SettingRow(painterResource(R.drawable.ic_settings_lock), "App Lock") {
                Toggle("App Lock", locked) { on ->
                    if (on) pinDialog = true else app.scope.launch { app.settings.setPin(null) }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
            SettingRow(
                painterResource(R.drawable.ic_settings_pin),
                "PIN protection & Fingerprint",
                onClick = { if (locked) securityDialog = true else pinDialog = true },
            ) { Chevron() }
        }

        Group("Data & Backup") {
            DataAction.entries.forEachIndexed { index, action ->
                if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                SettingRow(
                    painterResource(action.icon),
                    action.title,
                    onClick = { choose(action) },
                ) { Chevron() }
            }
        }

        Text(
            "Your journal stays on this phone and is not backed up to the cloud. Uninstalling the app deletes it, " +
                "so save a backup now and then.",
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }

    if (securityDialog && locked) {
        AlertDialog(
            onDismissRequest = { securityDialog = false },
            containerColor = colors.surfaceContainerLow,
            title = { Text("PIN & Fingerprint", style = heading(MaterialTheme.typography.titleLarge)) },
            text = {
                Column {
                    // Also offered before a fingerprint is saved on the phone, to say how to add one.
                    val status = biometricStatus(context)
                    if (status == BiometricManager.BIOMETRIC_SUCCESS || status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Unlock with fingerprint", Modifier.weight(1f))
                            Toggle("Unlock with fingerprint", settings.biometric && canUseBiometrics(context)) { on ->
                                if (on) turnOnFingerprint() else app.scope.launch { app.settings.setBiometric(false) }
                            }
                        }
                    }
                    TextButton(onClick = { securityDialog = false; pinDialog = true }) { Text("Change PIN", color = accent.strong) }
                }
            },
            confirmButton = { TextButton(onClick = { securityDialog = false }) { Text("Done", color = accent.strong) } },
        )
    }

    if (pinDialog) {
        PinSetupDialog(onDismiss = { pinDialog = false }) { pin ->
            pinDialog = false
            // Set first, so turning the lock on does not immediately lock the person out of this screen.
            lock.unlocked = true
            app.scope.launch { app.settings.setPin(pin) }
            // Offered once, when the lock is first turned on.
            if (!locked && !settings.biometric && canUseBiometrics(context)) offerFingerprint = true
        }
    }

    if (offerFingerprint) {
        ChoiceDialog(
            title = "Unlock with fingerprint?",
            message = "You can open Moment with your fingerprint. Your PIN keeps working too.",
            confirmLabel = "Turn on",
            onConfirm = { offerFingerprint = false; turnOnFingerprint() },
            dismissLabel = "Not now",
            onDismiss = { offerFingerprint = false },
            onClose = { offerFingerprint = false },
            confirmColor = accent.strong,
            onConfirmColor = accent.onStrong,
        )
    }

    if (allowAlarms) {
        ChoiceDialog(
            title = "Allow exact reminders",
            message = "Without \"Alarms & reminders\" this phone can show your reminder late, by up to an hour.",
            confirmLabel = "Open Settings",
            onConfirm = {
                allowAlarms = false
                if (Build.VERSION.SDK_INT >= 31) {
                    context.startActivity(
                        Intent(
                            android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                }
            },
            dismissLabel = "Not now",
            onDismiss = { allowAlarms = false },
            onClose = { allowAlarms = false },
            confirmColor = accent.strong,
            onConfirmColor = accent.onStrong,
        )
    }

    if (addFingerprint) {
        ChoiceDialog(
            title = "Add a fingerprint first",
            message = "This phone has no fingerprint saved. Add one in the phone's settings, then turn this on.",
            confirmLabel = "Open Settings",
            onConfirm = {
                addFingerprint = false
                context.startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            },
            dismissLabel = "Cancel",
            onDismiss = { addFingerprint = false },
            onClose = { addFingerprint = false },
            confirmColor = accent.strong,
            onConfirmColor = accent.onStrong,
        )
    }

    asking?.let { action ->
        ChoiceDialog(
            title = action.title,
            message = action.message,
            confirmLabel = action.confirm,
            onConfirm = {
                asking = null
                when (action) {
                    DataAction.PDF -> files.exportPdf()
                    DataAction.BACKUP -> files.backUp()
                    DataAction.RESTORE -> files.restore()
                }
            },
            dismissLabel = "Cancel",
            onDismiss = { asking = null },
            onClose = { asking = null },
            confirmColor = accent.strong,
            onConfirmColor = accent.onStrong,
        )
    }

    FileTaskDialog(task) { app.fileTask.value = FileTask.Idle }
}

/** The rows under "Data & Backup", with what each asks before going on. */
private enum class DataAction(val icon: Int, val title: String, val message: String, val confirm: String) {
    PDF(
        R.drawable.ic_settings_pdf,
        "PDF export",
        "Puts your memories and their photos in one file. It is not locked with your PIN, so anyone who " +
            "has the file can read it.",
        "Save PDF",
    ),
    BACKUP(
        R.drawable.ic_settings_backup,
        "Local backup",
        "Saves your journal, with photos and videos, in one file. The file is not locked, so keep it " +
            "somewhere private.",
        "Save",
    ),
    RESTORE(
        R.drawable.ic_settings_restore,
        "Restore backup",
        "Adds the memories from a backup file to your journal. Nothing is deleted. If a memory is in " +
            "both, the newer one is kept.",
        "Choose file",
    ),
}

/** Waits for an export, backup or restore, then says how it went. */
@Composable
private fun FileTaskDialog(task: FileTask, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    when (task) {
        FileTask.Idle -> Unit
        // Cannot be closed, so that nothing is changed halfway through.
        is FileTask.Working -> AlertDialog(
            onDismissRequest = {},
            containerColor = colors.surfaceContainerLow,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = accent.strong, strokeWidth = 2.dp)
                    Text(task.message)
                }
            },
            confirmButton = {},
        )
        is FileTask.Done -> AlertDialog(
            onDismissRequest = onClose,
            containerColor = colors.surfaceContainerLow,
            title = { Text(task.title, style = heading(MaterialTheme.typography.titleLarge)) },
            text = { Text(task.message) },
            confirmButton = { TextButton(onClick = onClose) { Text("OK", color = accent.strong) } },
        )
    }
}

/** A heading over one card of related rows. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) { Column(content = content) }
    }
}

@Composable
private fun SettingRow(
    icon: Painter,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

@Composable
private fun Chevron() = ChevronIcon(forward = true, description = null)

/** [label] is only for screen readers; the row beside it shows the text. */
@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val accent = accent()
    Switch(
        checked,
        onChange,
        Modifier.semantics { contentDescription = label },
        colors = SwitchDefaults.colors(checkedTrackColor = accent.strong, checkedThumbColor = accent.onStrong),
    )
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set a PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Use 4 to 8 digits. A forgotten PIN cannot be recovered.")
                PinField(pin, "New PIN", { pin = it })
                PinField(repeat, "Repeat PIN", { repeat = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(pin) }, enabled = pin.length >= 4 && pin == repeat) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
