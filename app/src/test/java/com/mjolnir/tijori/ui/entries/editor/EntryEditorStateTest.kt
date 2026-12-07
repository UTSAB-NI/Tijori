package com.mjolnir.tijori.ui.entries.editor

import com.mjolnir.tijori.domain.category
import com.mjolnir.tijori.domain.entry
import com.mjolnir.tijori.domain.model.EntryValidationError
import com.mjolnir.tijori.domain.model.SaveResult
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.domain.rules.EntryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryEditorStateTest {
    private fun file(id: String, size: Long = 1000, label: String? = null, mime: String = "image/jpeg") =
        EditorFile(id, label, mime, size, isNew = true)

    private fun ready(files: List<EditorFile> = listOf(file("f1"))) = EntryEditorState(
        title = "Passport", ownerId = "p1", categoryId = "c1", files = files,
    )

    @Test fun titleIsRequired() {
        assertEquals(EntryValidationError.TitleEmpty, validate(ready().copy(title = "   ")))
        assertFalse(ready().copy(title = "").canSave)
        assertTrue(ready().canSave)
    }

    @Test fun zeroFilesCannotSave() {
        val s = ready(emptyList())
        assertEquals(EntryValidationError.TooFewFiles, validate(s))
        assertFalse(s.canSave)
    }

    @Test fun twentyFirstFileIsRejectedWithMessage() {
        val twenty = (1..20).map { file("f$it") }
        val reason = rejectionFor(twenty, "image/jpeg", 10)
        assertEquals(FileRejection.TooMany, reason)
        assertTrue(rejectionMessage(reason!!).contains("20"))
        assertNull(rejectionFor(twenty.dropLast(1), "image/jpeg", 10))
    }

    @Test fun sizeLimitsApply() {
        assertEquals(FileRejection.TooLarge, rejectionFor(emptyList(), "application/pdf", EntryLimits.MAX_FILE_BYTES + 1))
        assertNull(rejectionFor(emptyList(), "application/pdf", EntryLimits.MAX_FILE_BYTES))
        val big = (1..6).map { file("f$it", EntryLimits.MAX_FILE_BYTES) } // 150 MB exactly
        assertEquals(FileRejection.EntryTooLarge, rejectionFor(big, "image/png", 1))
    }

    @Test fun onlyPdfAndImagesAreSupported() {
        assertEquals(FileRejection.NotSupported, rejectionFor(emptyList(), "text/plain", 1))
        assertNull(rejectionFor(emptyList(), "application/pdf", 1))
        assertNull(rejectionFor(emptyList(), "image/webp", 1))
    }

    @Test fun reorderAndRemoveKeepOrderContiguous() {
        val files = listOf(file("a"), file("b"), file("c"))
        assertEquals(listOf("b", "a", "c"), moveFile(files, 0, 1).map { it.fileId })
        assertEquals(listOf("a", "c", "b"), moveFile(files, 2, -1).map { it.fileId })
        assertEquals(files, moveFile(files, 0, -1)) // out of range ignored
        assertEquals(files, moveFile(files, 2, 1))
        assertEquals(listOf("a", "c"), removeFileAt(files, 1).map { it.fileId })
        assertEquals(files, removeFileAt(files, 5))
        assertEquals(listOf("a", "b", "c", "d"), addFile(files, file("d")).map { it.fileId })
    }

    @Test fun draftKeepsFileOrderAndSanitizesLabels() {
        val s = ready(listOf(file("a", label = "  Front  "), file("b", label = "   ")))
        val draft = toDraft(null, s, "p1", "c1", false, false, com.mjolnir.tijori.domain.model.SupersedeDecision.Ask)
        assertEquals(listOf("a", "b"), draft.files.map { it.fileId })
        assertEquals(listOf("Front", null), draft.files.map { it.label })
        assertEquals("Passport", draft.title)
    }

    @Test fun labelPresetsFollowCategory() {
        assertEquals(listOf("Front", "Back"), labelPresets(category(keepsOne = true), 2))
        assertEquals(listOf("Page 1", "Page 2", "Page 3"), labelPresets(category(keepsOne = false), 3))
        assertEquals(listOf("Page 1"), labelPresets(null, 0))
        assertEquals(listOf("x"), relabelFile(listOf(file("a")), 0, "x").map { it.label })
    }

    @Test fun supersedeOfferOnlyForNewEntries() {
        val result = SaveResult.NeedsSupersedeOffer(listOf("e1", "e2"))
        assertEquals(2, supersedeOfferFor(isNew = true, result = result)?.existingCount)
        assertNull(supersedeOfferFor(isNew = false, result = result))
        assertNull(supersedeOfferFor(isNew = true, result = SaveResult.Saved("x")))
        // The rule underneath: editing never offers; only the same owner's non-archived entries count.
        val existing = listOf(entry(ownerId = "p1"))
        assertTrue(EntryRules.needsSupersedeOffer(true, "p1", existing, isNew = true))
        assertFalse(EntryRules.needsSupersedeOffer(true, "p1", existing, isNew = false))
    }

    @Test fun notificationPermissionAskedOnlyOnFirstExpiry() {
        assertTrue(shouldRequestNotificationPermission(null, 20000L, alreadyAsked = false))
        assertFalse(shouldRequestNotificationPermission(null, 20000L, alreadyAsked = true))
        assertFalse(shouldRequestNotificationPermission(20000L, 20001L, alreadyAsked = false))
        assertFalse(shouldRequestNotificationPermission(null, null, alreadyAsked = false))
    }

    @Test fun saveDisabledWhileSavingOrImporting() {
        assertTrue(ready().canSave)
        assertFalse(ready().copy(isSaving = true).canSave)
        assertFalse(ready().copy(isImporting = true).canSave)
        assertFalse(ready().copy(isLoading = true).canSave)
        assertFalse(ready().copy(ownerId = null).canSave)
    }
}

class OrphansOnClearTest {
    private val staged = setOf("a", "b")

    @Test fun discardsStagedWhenIdle() = assertEquals(staged, orphansOnClear(false, false, staged))

    @Test fun keepsStagedWhenCommitted() = assertTrue(orphansOnClear(true, false, staged).isEmpty())

    @Test fun keepsStagedWhileSaveInFlight() = assertTrue(orphansOnClear(false, true, staged).isEmpty())
}

class EditorAutoTitleTest {
    private val files = listOf(EditorFile("f", null, "image/jpeg", 10, isNew = true))

    @Test
    fun blankTitleFallsBackToGeneratedName() {
        val s = EntryEditorState(ownerId = "o", categoryId = "c", autoTitle = "Servicing invoice 2027-07-02", files = files)
        assertEquals("Servicing invoice 2027-07-02", effectiveTitle(s))
        assertEquals(null, validate(s))
        assertEquals("Servicing invoice 2027-07-02", toDraft(null, s, "o", "c", false, false, SupersedeDecision.Ask).title)
    }

    @Test
    fun typedTitleWinsAndNoNameAtAllStaysInvalid() {
        val typed = EntryEditorState(title = " Mine ", autoTitle = "X 2027-01-01", files = files)
        assertEquals("Mine", effectiveTitle(typed))
        assertEquals(EntryValidationError.TitleEmpty, validate(EntryEditorState(files = files)))
    }

    @Test
    fun amountIsParsedIntoTheDraftAndBadTextBlocksSaving() {
        val ok = EntryEditorState(ownerId = "o", categoryId = "c", title = "t", amountText = "1,250.5", files = files)
        assertEquals(125_050L, toDraft(null, ok, "o", "c", false, false, SupersedeDecision.Ask).amountMinor)
        assertTrue(ok.canSave)
        assertFalse(ok.copy(amountText = "12x").canSave)
    }
}

class EditorAutoNameFollowTest {
    @Test
    fun untouchedTitleFollowsTheSuggestion() {
        val s = EntryEditorState(autoTitle = "Food 2027-07-01", title = "Food 2027-07-01")
        val next = applyAutoTitle(s, "Scooter 2027-07-01")
        assertEquals("Scooter 2027-07-01", next.title)
        assertEquals("Scooter 2027-07-01", next.autoTitle)
    }

    @Test
    fun editedTitleIsNeverOverwritten() {
        val s = EntryEditorState(autoTitle = "A", title = "My own name", titleEdited = true)
        val next = applyAutoTitle(s, "B")
        assertEquals("My own name", next.title)
        assertEquals("B", next.autoTitle)
    }

    @Test
    fun useAutomaticNameRestoresAndResumesFollowing() {
        val s = EntryEditorState(autoTitle = "B", title = "Mine", titleEdited = true)
        val back = useAutomaticName(s)
        assertEquals("B", back.title)
        assertFalse(back.titleEdited)
        assertEquals("C", applyAutoTitle(back, "C").title)
    }

    @Test
    fun noPrefixMeansEmptySuggestionAndEmptyTitle() {
        val next = applyAutoTitle(EntryEditorState(), "")
        assertEquals("", next.title)
    }
}

class PrefixSourceTest {
    private fun folder(prefix: String) = com.mjolnir.tijori.domain.model.Folder("f", "Scooter", prefix)
    private fun cat(prefix: String) = category().copy(name = "Finance", namePrefix = prefix)

    @Test
    fun folderPrefixWinsThenCategoryThenNone() {
        assertEquals(PrefixKind.Folder, prefixSource(folder("Svc"), cat("Cat"))?.kind)
        assertEquals(PrefixKind.Category, prefixSource(folder(""), cat("Cat"))?.kind)
        assertEquals(PrefixKind.Category, prefixSource(null, cat("Cat"))?.kind)
        assertNull(prefixSource(folder(" "), cat("")))
        assertNull(prefixSource(null, null))
    }

    @Test
    fun sourceCarriesNameAndPrefix() {
        val src = prefixSource(folder("Svc"), null)!!
        assertEquals("Scooter", src.name)
        assertEquals("Svc", src.prefix)
    }
}

class FailedSaveRestoreTest {
    private fun f(id: String, isNew: Boolean) = EditorFile(id, "L$id", "image/jpeg", 10, isNew)

    @Test
    fun editedPageGoesBackToItsSavedOriginalInPlace() {
        val a = f("A", false)
        val files = listOf(f("X", false), f("B", true), f("Y", true))
        val (out, restored) = filesAfterFailedSave(files, gone = setOf("B", "Y"), replaced = mapOf("B" to a))
        assertEquals(listOf("X", "A"), out.map { it.fileId })
        assertEquals(setOf("A"), restored)
    }

    @Test
    fun plainNewFilesAreJustDroppedAndSavedFilesStay() {
        val files = listOf(f("S", false), f("N", true))
        val (out, restored) = filesAfterFailedSave(files, gone = setOf("N"), replaced = emptyMap())
        assertEquals(listOf("S"), out.map { it.fileId })
        assertTrue(restored.isEmpty())
    }
}

class SuggestionVisibilityTest {
    private val target = com.mjolnir.tijori.domain.rules.SuggestionTarget.ExpiryDate(java.time.LocalDate.of(2030, 7, 1))
    private val all = listOf(com.mjolnir.tijori.domain.rules.Suggestion(target))

    @Test
    fun appliedAndHiddenSuggestionsAreNotShown() {
        assertEquals(1, visibleSuggestions(EntryEditorState(), all).size)
        assertTrue(visibleSuggestions(EntryEditorState(expiryDay = java.time.LocalDate.of(2030, 7, 1).toEpochDay()), all).isEmpty())
        assertTrue(visibleSuggestions(EntryEditorState(suggestionsHidden = true), all).isEmpty())
    }

    @Test
    fun amountAndFieldValuesCountAsApplied() {
        val amount = com.mjolnir.tijori.domain.rules.SuggestionTarget.Amount(185_000)
        assertTrue(isApplied(EntryEditorState(amountText = "1,850.00"), amount))
        val f = com.mjolnir.tijori.domain.rules.SuggestionTarget.Field("n", "Licence number", "MH12", false)
        assertTrue(isApplied(EntryEditorState(fieldValues = mapOf("n" to " MH12 ")), f))
        assertFalse(isApplied(EntryEditorState(fieldValues = mapOf("n" to "OTHER")), f))
    }
}
