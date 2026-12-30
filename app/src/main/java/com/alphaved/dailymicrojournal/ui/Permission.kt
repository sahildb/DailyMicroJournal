package com.alphaved.dailymicrojournal.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Returns a way to run [then] once [permission] is allowed. Android asks the first time. After a
 * refusal, the app says that the permission is needed and offers its page in the phone's settings.
 */
@Composable
fun rememberPermission(
    permission: String,
    title: String,
    message: String,
    lock: LockViewModel,
    then: () -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var explaining by rememberSaveable { mutableStateOf(false) }

    /** Refused once. False before the first question, and once Android has stopped asking. */
    fun refused() = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        lock.externalScreenDone()
        if (allowed) then()
        // Android has stopped asking, so it may have shown nothing at all: say what is wrong here.
        else if (!refused()) explaining = true
    }

    if (explaining) {
        ChoiceDialog(
            title = title,
            message = message,
            confirmLabel = "Open Settings",
            onConfirm = {
                explaining = false
                lock.expectExternalScreen()
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            dismissLabel = "Cancel",
            onDismiss = { explaining = false },
            onClose = { explaining = false },
            confirmColor = accent().strong,
            onConfirmColor = accent().onStrong,
        )
    }

    return {
        when {
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED -> then()
            refused() -> explaining = true
            else -> {
                lock.expectExternalScreen()
                request.launch(permission)
            }
        }
    }
}
