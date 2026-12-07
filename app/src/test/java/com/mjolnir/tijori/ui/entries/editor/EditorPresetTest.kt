package com.mjolnir.tijori.ui.entries.editor

import com.mjolnir.tijori.ui.entries.cat
import com.mjolnir.tijori.ui.entries.person
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorPresetTest {
    private val people = listOf(person("me", isMe = true), person("dad", 1))
    private val categories = listOf(cat("a"), cat("hid", hidden = true), cat("other", fallback = true))

    private fun resolve(preset: EditorPreset = EditorPreset(), last: String? = null) =
        resolveInitialSelection(people, categories, last, preset)

    @Test
    fun noPresetKeepsTheNormalDefaults() {
        assertEquals(InitialSelection("me", "other"), resolve())
        assertEquals(InitialSelection("dad", "other"), resolve(last = "dad"))
    }

    @Test
    fun presetCategoryAndOwnerWin() {
        assertEquals(InitialSelection("dad", "a"), resolve(EditorPreset("a", "dad"), last = "me"))
    }

    @Test
    fun presetCategoryOnlyKeepsLastUsedOwner() {
        assertEquals(InitialSelection("dad", "a"), resolve(EditorPreset(categoryId = "a"), last = "dad"))
    }

    @Test
    fun hiddenOrUnknownCategoryFallsBackToDefault() {
        assertEquals("other", resolve(EditorPreset(categoryId = "hid")).categoryId)
        assertEquals("other", resolve(EditorPreset(categoryId = "missing")).categoryId)
    }

    @Test
    fun unknownOwnerFallsBackToLastUsedThenMe() {
        assertEquals("dad", resolve(EditorPreset(ownerId = "gone"), last = "dad").ownerId)
        assertEquals("me", resolve(EditorPreset(ownerId = "gone")).ownerId)
    }

    @Test
    fun noFallbackCategoryUsesFirstVisible() {
        val sel = resolveInitialSelection(people, listOf(cat("hid", hidden = true), cat("b")), null, EditorPreset())
        assertEquals("b", sel.categoryId)
    }
}

class OrderedFoldersTest {
    private val folders = listOf(
        com.mjolnir.tijori.domain.model.Folder("1", "Scooter"),
        com.mjolnir.tijori.domain.model.Folder("2", "EMI"),
        com.mjolnir.tijori.domain.model.Folder("3", "Trip"),
    )

    @Test
    fun foldersUsedInTheCategoryComeFirstThenByName() {
        assertEquals(listOf("3", "2", "1"), orderedFolders(folders, setOf("3")).map { it.id })
        assertEquals(listOf("2", "3", "1"), orderedFolders(folders, setOf("2", "3")).map { it.id })
    }

    @Test
    fun noUsedFoldersMeansPlainNameOrder() {
        assertEquals(listOf("2", "1", "3"), orderedFolders(folders, emptySet()).map { it.id })
    }
}
