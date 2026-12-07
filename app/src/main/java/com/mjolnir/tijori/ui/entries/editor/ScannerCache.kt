package com.mjolnir.tijori.ui.entries.editor

import android.content.Context
import java.io.File

/** Plaintext ML Kit scanner pages live here; they must not outlive a scan, a lock or the process. */
object ScannerCache {
    const val DIR_NAME = "mlkit_docscan_ui_client"

    /** Blocking file I/O: call from a background thread. */
    fun sweep(context: Context) {
        File(context.cacheDir, DIR_NAME).deleteRecursively()
    }
}
