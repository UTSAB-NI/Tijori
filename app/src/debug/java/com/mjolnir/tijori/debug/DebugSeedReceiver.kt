package com.mjolnir.tijori.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.util.Log
import com.mjolnir.tijori.domain.model.DraftFile
import com.mjolnir.tijori.domain.model.EntryDraft
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.model.SaveResult
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import com.mjolnir.tijori.security.SecureFileStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.UUID

/**
 * Debug-only seeder for UI measurements (exported only via src/debug/AndroidManifest.xml).
 *
 * adb shell am broadcast -a com.mjolnir.tijori.debug.SEED -p com.mjolnir.tijori \
 *     --ei count 60 --ei pdfPages 30 [--ez clear true]
 *
 * `clear` first deletes every entry titled "Seed ..." and its vault files, then `count` new
 * entries "Seed NN" are created with 1-3 files each (generated JPEG and PDF), cycling through
 * owners, visible categories and folders (two extra people and two folders are created when
 * missing) and expiry dates (some within 30 days, one expired). Uses only the device key, so
 * no unlock is needed. Generated content is synthetic; nothing sensitive is logged.
 */
class DebugSeedReceiver : BroadcastReceiver() {

    // Kotlin cannot call the generated Hilt_ super.onReceive, so reach the singletons via an entry point.
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun entries(): EntryRepository
        fun persons(): PersonRepository
        fun categories(): CategoryRepository
        fun folders(): FolderRepository
        fun fileStore(): SecureFileStore
    }

    private lateinit var deps: Deps

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        deps = EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java)
        val count = intent.getIntExtra("count", 0).coerceIn(0, MAX_COUNT)
        val pdfPages = intent.getIntExtra("pdfPages", 3).coerceIn(1, MAX_PDF_PAGES)
        val clear = intent.getBooleanExtra("clear", false)

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (clear) {
                    val removed = clearSeeded()
                    Log.i(TAG, "cleared $removed seeded entries")
                }
                if (count > 0) seed(count, pdfPages)
                Log.i(TAG, "seeded $count entries (pdfPages=$pdfPages)")
            } catch (e: Exception) {
                Log.e(TAG, "seeding failed: ${e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun clearSeeded(): Int {
        val today = LocalDate.now()
        val seeded = listOf(false, true).flatMap { archived ->
            deps.entries().observeSummaries(EntryFilter(query = SEED_PREFIX, archivedOnly = archived), today).first()
        }.filter { it.entry.title.startsWith(SEED_PREFIX) }
        for (summary in seeded) {
            // The repository deletes the rows and returns the file ids; the vault files go after.
            for (fileId in deps.entries().delete(summary.entry.id)) deps.fileStore().delete(fileId)
        }
        return seeded.size
    }

    private suspend fun ensureLookups(): Triple<List<String>, List<String>, List<String>> {
        for (name in EXTRA_PEOPLE) deps.persons().create(name)
        for (name in EXTRA_FOLDERS) deps.folders().create(name)
        val people = deps.persons().observeAll().first().map { it.id }
        val categories = deps.categories().observeAll().first().filter { !it.hidden }.map { it.id }
        val folders = deps.folders().observeAll().first().map { it.id }
        return Triple(people, categories, folders)
    }

    private suspend fun seed(count: Int, pdfPages: Int) {
        val (people, categories, folders) = ensureLookups()
        val today = LocalDate.now()
        for (i in 1..count) {
            val fileCount = 1 + (i % 3)
            val files = ArrayList<DraftFile>(fileCount)
            try {
                for (f in 0 until fileCount) files += seedFile(i * 7 + f, isPdf = (i + f) % 2 == 0, pdfPages, f)
                val result = deps.entries().create(
                    EntryDraft(
                        id = null,
                        title = "Seed %02d".format(i),
                        ownerId = people[i % people.size],
                        categoryId = categories[i % categories.size],
                        // Every third entry is folderless.
                        folderId = if (i % 3 == 0 || folders.isEmpty()) null else folders[i % folders.size],
                        docDate = today.minusDays((i * 11L) % 700),
                        expiryDate = expiryFor(i, today),
                        note = "",
                        pinned = i % 10 == 0,
                        archived = false,
                        files = files,
                        supersede = SupersedeDecision.KeepBoth,
                    ),
                )
                check(result is SaveResult.Saved) { "not saved" }
            } catch (e: Exception) {
                for (file in files) deps.fileStore().delete(file.fileId)
                throw e
            }
        }
    }

    /** Entry 1 is expired, every 4th expires within 30 days, every 4th+2 later, the rest have none. */
    private fun expiryFor(index: Int, today: LocalDate): LocalDate? = when {
        index == 1 -> today.minusDays(3)
        index % 4 == 0 -> today.plusDays((index % 28) + 1L)
        index % 4 == 2 -> today.plusDays(60L + index)
        else -> null
    }

    private suspend fun seedFile(seed: Int, isPdf: Boolean, pdfPages: Int, position: Int): DraftFile {
        val bytes = if (isPdf) generatePdf(seed, pdfPages) else generateJpeg(seed)
        val fileId = UUID.randomUUID().toString()
        val stored = deps.fileStore().encrypt(fileId, ByteArrayInputStream(bytes))
        return DraftFile(
            fileId = fileId,
            label = LABELS.getOrNull(position),
            mimeType = if (isPdf) "application/pdf" else "image/jpeg",
            sizeBytes = stored.plainSizeBytes,
        )
    }

    private fun generateJpeg(index: Int): ByteArray {
        val bmp = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        try {
            drawPage(Canvas(bmp), 1200, 1600, index, "Image")
            return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    private fun generatePdf(index: Int, pages: Int): ByteArray {
        val pdf = PdfDocument()
        try {
            for (p in 1..pages) {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, p).create())
                drawPage(page.canvas, 595, 842, index * 31 + p, "Page $p/$pages")
                pdf.finishPage(page)
            }
            return ByteArrayOutputStream().also { pdf.writeTo(it) }.toByteArray()
        } finally {
            pdf.close()
        }
    }

    private fun drawPage(canvas: Canvas, w: Int, h: Int, seed: Int, label: String) {
        val hue = (seed * 37 % 360).toFloat()
        canvas.drawColor(Color.HSVToColor(floatArrayOf(hue, 0.25f, 0.95f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.HSVToColor(floatArrayOf(hue, 0.6f, 0.6f))
        for (row in 0 until 12) {
            canvas.drawRect(w * 0.1f, h * (0.1f + row * 0.07f), w * (0.4f + 0.05f * ((seed + row) % 10)), h * (0.1f + row * 0.07f + 0.03f), paint)
        }
        paint.color = Color.DKGRAY
        paint.textSize = w * 0.08f
        canvas.drawText("Seed $label", w * 0.1f, h * 0.06f, paint)
    }

    private companion object {
        const val ACTION = "com.mjolnir.tijori.debug.SEED"
        const val TAG = "DebugSeed"
        const val SEED_PREFIX = "Seed "
        const val MAX_COUNT = 500
        const val MAX_PDF_PAGES = 200
        val EXTRA_PEOPLE = listOf("Seed Spouse", "Seed Parent")
        val EXTRA_FOLDERS = listOf("Seed Scooter", "Seed Apartment")
        val LABELS = listOf("Front", "Back", "Page 3")
    }
}
