package com.mjolnir.tijori.ui.entries.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.mjolnir.tijori.security.AppLockManager
import com.mjolnir.tijori.util.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the scanner can be started in this process; a startup failure turns it off for the session. */
@Singleton
class ScannerSession @Inject constructor() {
    private val _available = MutableStateFlow(true)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    fun markUnavailable() {
        _available.value = false
    }
}

/** Handle to start the document scanner; created by [rememberScannerLauncher]. */
@Stable
class ScannerLauncher internal constructor(private val start: () -> Unit) {
    fun launch() = start()
}

private const val SCAN_PAGE_LIMIT = 10

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Registers the ML Kit document scanner. [ScannerLauncher.launch] requests the scan intent, then
 * pauses the app lock and launches it; the pause ends in every result path (pages, cancel, error).
 * A failure to start marks the scanner unavailable for the session and calls [onUnavailable].
 * Result callbacks are invoked on the main thread; [onPages] receives `file://` page URIs.
 */
@Composable
fun rememberScannerLauncher(
    appLockManager: AppLockManager,
    session: ScannerSession,
    onPages: (List<Uri>) -> Unit,
    onNoPages: () -> Unit,
    onUnavailable: () -> Unit,
): ScannerLauncher {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnPages by rememberUpdatedState(onPages)
    val currentOnNoPages by rememberUpdatedState(onNoPages)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        appLockManager.endExternalFlow()
        val pages = if (result.resultCode == Activity.RESULT_OK) {
            runCatching {
                GmsDocumentScanningResult.fromActivityResultIntent(result.data)
                    ?.pages.orEmpty().map { it.imageUri }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        if (pages.isEmpty()) currentOnNoPages() else currentOnPages(pages)
    }

    return remember(launcher, scope, context, appLockManager, session) {
        ScannerLauncher {
            scope.launch {
                val activity = context.findActivity()
                try {
                    check(activity != null) { "No activity" }
                    val options = GmsDocumentScannerOptions.Builder()
                        .setGalleryImportAllowed(true)
                        .setPageLimit(SCAN_PAGE_LIMIT)
                        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                        .build()
                    val sender = GmsDocumentScanning.getClient(options).getStartScanIntent(activity).await()
                    appLockManager.beginExternalFlow()
                    try {
                        launcher.launch(IntentSenderRequest.Builder(sender).build())
                    } catch (e: Exception) {
                        appLockManager.endExternalFlow()
                        throw e
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Never surface the exception text; fall back to the picker for this session.
                    session.markUnavailable()
                    currentOnUnavailable()
                }
            }
        }
    }
}
