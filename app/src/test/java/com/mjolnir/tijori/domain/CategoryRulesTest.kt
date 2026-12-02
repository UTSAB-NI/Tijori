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
}
