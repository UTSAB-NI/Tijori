package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.rules.FieldRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldRulesTest {
    private fun field(id: String, kind: FieldKind = FieldKind.Text, category: String = "c") =
        CategoryField(id, category, "L$id", kind, 0)

    @Test fun labelIsTrimmedAndBounded() {
        assertEquals("Licence no", FieldRules.cleanLabel("  Licence no "))
        assertNull(FieldRules.cleanLabel("   "))
        assertNull(FieldRules.cleanLabel("x".repeat(FieldRules.MAX_LABEL + 1)))
    }

    @Test fun duplicateLabelIgnoresCaseAndSpaces() {
        assertTrue(FieldRules.isDuplicate(" class ", listOf("Class", "Office")))
        assertFalse(FieldRules.isDuplicate("Number", listOf("Class")))
    }

    @Test fun movingSwapsWithinBounds() {
        val ids = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), FieldRules.moved(ids, "a", 1))
        assertEquals(listOf("a", "c", "b"), FieldRules.moved(ids, "c", -1))
        assertNull(FieldRules.moved(ids, "a", -1))
        assertNull(FieldRules.moved(ids, "zz", 1))
    }

    @Test fun valuesAreCleanedPerKind() {
        assertEquals("MH12 AB 1234", FieldRules.cleanValue(FieldKind.Number, "  MH12 AB 1234 "))
        assertNull(FieldRules.cleanValue(FieldKind.Text, "   "))
        assertEquals("2027-07-02", FieldRules.cleanValue(FieldKind.Date, "2027-07-02"))
        assertNull(FieldRules.cleanValue(FieldKind.Date, "02/07/2027"))
        assertEquals(FieldRules.MAX_VALUE, FieldRules.cleanValue(FieldKind.Text, "y".repeat(500))!!.length)
    }

    @Test fun onlyTheCategorysFieldsAreStorableAndBlanksDrop() {
        val fields = listOf(field("a"), field("b", FieldKind.Date))
        val stored = FieldRules.storable(fields, mapOf("a" to " x ", "b" to "nope", "other" to "ignored"))
        assertEquals(mapOf("a" to "x"), stored)
    }
}
