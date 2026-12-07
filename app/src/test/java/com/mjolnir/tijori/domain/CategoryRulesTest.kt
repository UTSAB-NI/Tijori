package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.DeleteCategoryResult
import com.mjolnir.tijori.domain.rules.CategoryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryRulesTest {
    @Test fun defaultCannotBeDeleted() {
        val c = category(isDefault = true)
        assertFalse(CategoryRules.canDelete(c, 0))
        assertEquals(DeleteCategoryResult.Protected, CategoryRules.deletion(c, 0))
    }
    @Test fun fallbackCannotBeHidden() = assertFalse(CategoryRules.canHide(category(isDefault = true, isFallback = true)))
    @Test fun nonFallbackCanBeHidden() = assertTrue(CategoryRules.canHide(category(isDefault = true)))
    @Test fun emptyCustomCanBeDeleted() = assertTrue(CategoryRules.canDelete(category(), 0))
    @Test fun nonEmptyCustomBlocked() {
        val c = category()
        assertFalse(CategoryRules.canDelete(c, 3))
        assertEquals(DeleteCategoryResult.HasEntries(3), CategoryRules.deletion(c, 3))
    }

    @Test fun visibleReorderKeepsHiddenSlots() {
        val all = listOf("a", "h", "b", "c")
        assertEquals(listOf("c", "h", "a", "b"), CategoryRules.applyVisibleOrder(all, listOf("c", "a", "b")))
    }

    @Test fun unchangedOrderIsReturnedAsIs() {
        val all = listOf("a", "b")
        assertEquals(all, CategoryRules.applyVisibleOrder(all, listOf("a", "b")))
    }

    @Test fun unknownOrDuplicateIdsAreIgnored() {
        val all = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), CategoryRules.applyVisibleOrder(all, listOf("b", "x", "a", "b")))
    }
}
