package com.mjolnir.tijori.util

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns

data class PickedFileInfo(val displayName: String, val mimeType: String, val sizeBytes: Long)

/** Asks the provider (Drive, Downloads, Gallery...) for the file's name, size and type. */
fun ContentResolver.queryFileInfo(uri: Uri): PickedFileInfo {
    var name = "document"
    var size = -1L
    query(uri, null, null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val s = c.getColumnIndex(OpenableColumns.SIZE)
            if (n >= 0 && !c.isNull(n)) name = c.getString(n)
            if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
        }
    }
    return PickedFileInfo(name, getType(uri) ?: "application/octet-stream", size)
}
