package com.mjolnir.tijori.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {
    @Test fun unknownStoredValuesFallBackToDefaults() {
        assertEquals(ThemeMode.System, ThemeMode.parse(null))
        assertEquals(ThemeMode.System, ThemeMode.parse("nope"))
        assertEquals(ThemeMode.Black, ThemeMode.parse("Black"))
        assertEquals(Accent.Gold, Accent.parse("zzz"))
        assertEquals(Accent.Rose, Accent.parse("Rose"))
    }

    @Test fun homeOrderKeepsStoredOrderAndAppendsNewSections() {
        val order = HomeSection.parseOrder("Pinned,Hero,Bogus,Pinned")
        assertEquals(listOf(HomeSection.Pinned, HomeSection.Hero, HomeSection.Expired, HomeSection.ExpiringSoon), order)
        assertEquals(HomeSection.DefaultOrder, HomeSection.parseOrder(null))
    }

    @Test fun hiddenSectionsParseIgnoringUnknownNames() {
        assertEquals(setOf(HomeSection.Hero, HomeSection.Expired), HomeSection.parseHidden("Hero,Nope,Expired"))
        assertTrue(HomeSection.parseHidden("").isEmpty())
    }
}
