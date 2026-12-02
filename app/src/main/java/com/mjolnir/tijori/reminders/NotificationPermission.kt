package com.mjolnir.tijori.reminders

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

object NotificationPermission {
    /** Below API 33 no runtime permission exists, so it counts as granted. */
    fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}

/** Asks for notification permission in context; [request] reports the outcome via its callback. */
@Stable
class NotificationPermissionRequester internal constructor(
    private val launch: (onResult: (Boolean) -> Unit) -> Unit,
) {
    fun request(onResult: (granted: Boolean) -> Unit = {}) = launch(onResult)
}

@Composable
fun rememberNotificationPermissionRequester(): NotificationPermissionRequester {
    val context = LocalContext.current
    val pending = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending[0]?.invoke(granted)
        pending[0] = null
    }
    val currentContext by rememberUpdatedState(context)
    return remember(launcher) {
        NotificationPermissionRequester { onResult ->
            if (NotificationPermission.isGranted(currentContext)) {
                onResult(true)
            } else {
                pending[0] = onResult
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
