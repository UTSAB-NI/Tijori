package com.mjolnir.tijori.ui.organize

import com.mjolnir.tijori.domain.category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult
import com.mjolnir.tijori.domain.model.DeletePersonResult
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_CATEGORY_COLOR_KEY
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_CATEGORY_ICON_KEY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizeLogicTest {
    private val subject = DeleteSubject("c1", "Pets")

    @Test
    fun nameMessages() {
        assertNull(nameErrorMessage(NameCheck.Valid("x")))
        assertEquals("Enter a name", nameErrorMessage(NameCheck.Empty))
        assertEquals("Use at most 40 characters", nameErrorMessage(NameCheck.TooLong))
        assertEquals("That name is already in use", nameErrorMessage(NameCheck.Duplicate))
    }

    @Test
    fun categoryNameValidation() {
        val state = CategoryEditState(name = "  pets ")
        assertEquals(NameCheck.Valid("pets"), state.validate(listOf("Other")))
        assertEquals(NameCheck.Duplicate, state.validate(listOf("Pets")))
        assertEquals(NameCheck.Valid("pets"), state.validate(listOf("Pets"), ignoring = "Pets"))
        assertEquals(NameCheck.Empty, CategoryEditState(name = " ").validate(emptyList()))
        assertEquals(NameCheck.TooLong, CategoryEditState(name = "a".repeat(41)).validate(emptyList()))
    }

    @Test
    fun personAndFolderNameValidation() {
        val people = listOf(Person("p1", "Me", true, 0), Person("p2", "Sam", false, 1))
        assertEquals(NameCheck.Duplicate, validatePersonName("sam", people))
        assertEquals(NameCheck.Valid("Sam"), validatePersonName("Sam", people, ignoring = "Sam"))
        val folders = listOf(Folder("f1", "Trip"))
        assertEquals(NameCheck.Duplicate, validateFolderName(" trip", folders))
        assertEquals(NameCheck.Valid("Tax"), validateFolderName("Tax", folders))
    }

    @Test
    fun iconAndColourDefaults() {
        val fresh = CategoryEditState()
        assertEquals(DEFAULT_CATEGORY_ICON_KEY, fresh.iconKey)
        assertEquals(DEFAULT_CATEGORY_COLOR_KEY, fresh.colorKey)
        assertEquals(DEFAULT_CATEGORY_ICON_KEY, fresh.withIcon("").iconKey)
        assertEquals(DEFAULT_CATEGORY_COLOR_KEY, fresh.withColor("nope").colorKey)
        assertEquals("star", fresh.withIcon("star").iconKey)
        assertEquals("error", fresh.withColor("error").colorKey)
        // An existing category with unknown keys is normalised when edited.
        val of = CategoryEditState.of(category(keepsOne = true))
        assertEquals(DEFAULT_CATEGORY_ICON_KEY, of.iconKey)
        assertEquals(DEFAULT_CATEGORY_COLOR_KEY, of.colorKey)
        assertTrue(of.keepsOne)
    }

    @Test
    fun hideDisabledForFallbackOnly() {
        assertFalse(canHideCategory(category(isDefault = true, isFallback = true)))
        assertTrue(canHideCategory(category(isDefault = true)))
        assertTrue(canHideCategory(category()))
    }

    @Test
    fun deleteDisabledForDefaultsAndMe() {
        assertFalse(canDeleteCategory(category(isDefault = true)))
        assertFalse(canDeleteCategory(category(isDefault = true, isFallback = true)))
        assertTrue(canDeleteCategory(category()))
        assertFalse(canDeletePerson(Person("m", "Me", true, 0)))
        assertTrue(canDeletePerson(Person("p", "Sam", false, 1)))
    }

    @Test
    fun emptySubjectGoesIdleConfirmDone() {
        var state: DeleteFlow = DeleteFlows.start(subject, entryCount = 0)
        assertEquals(DeleteFlow.Confirm(subject), state)
        state = DeleteFlows.onOutcome(state, DeleteCategoryResult.Deleted.toOutcome())
        assertEquals(DeleteFlow.Done, state)
    }

    @Test
    fun subjectWithEntriesIsBlockedThenPickedThenDone() {
        var state: DeleteFlow = DeleteFlows.start(subject, entryCount = 3)
        assertEquals(DeleteFlow.Blocked(subject, 3), state)
        state = DeleteFlows.beginMove(state)
        assertEquals(DeleteFlow.PickTarget(subject, 3, null), state)
        assertFalse(DeleteFlows.canConfirmMove(state))
        assertEquals(state, DeleteFlows.onMoved(state))
        state = DeleteFlows.selectTarget(state, "c2")
        assertTrue(DeleteFlows.canConfirmMove(state))
        assertEquals(DeleteFlow.Done, DeleteFlows.onMoved(state))
    }

    @Test
    fun repositoryDiscoveringEntriesMovesConfirmToBlocked() {
        val state = DeleteFlows.start(subject, 0)
        assertEquals(
            DeleteFlow.Blocked(subject, 2),
            DeleteFlows.onOutcome(state, DeletePersonResult.HasEntries(2).toOutcome()),
        )
        assertEquals(DeleteFlow.Idle, DeleteFlows.onOutcome(state, DeleteCategoryResult.Protected.toOutcome()))
    }

    @Test
    fun invalidTransitionsAreIgnored() {
        val idle = DeleteFlow.Idle
        assertEquals(idle, DeleteFlows.beginMove(idle))
        assertEquals(idle, DeleteFlows.selectTarget(idle, "x"))
        assertEquals(idle, DeleteFlows.onOutcome(idle, DeleteOutcome.Deleted))
        val blocked = DeleteFlows.start(subject, 1)
        assertEquals(blocked, DeleteFlows.onOutcome(blocked, DeleteOutcome.Deleted))
        // The subject itself is never a valid target.
        val pick = DeleteFlows.beginMove(blocked)
        assertEquals(pick, DeleteFlows.selectTarget(pick, subject.id))
        assertEquals(DeleteFlow.Idle, DeleteFlows.cancel())
    }
}
