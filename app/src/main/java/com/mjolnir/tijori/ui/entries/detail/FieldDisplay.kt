package com.mjolnir.tijori.ui.entries.detail

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.model.FieldValue
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What to show for a field value: dates in the phone's format, everything else as typed. */
fun displayValue(fv: FieldValue): String =
    if (fv.field.kind == FieldKind.Date) {
        runCatching { LocalDate.parse(fv.value).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
            .getOrDefault(fv.value)
    } else {
        fv.value
    }

/** Copies [text] and marks the clip sensitive, so keyboards and clipboard previews do not show it (Android 13+). */
fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(label, text)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    clipboard.setPrimaryClip(clip)
    // Android 13+ shows its own "copied" confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }
}
