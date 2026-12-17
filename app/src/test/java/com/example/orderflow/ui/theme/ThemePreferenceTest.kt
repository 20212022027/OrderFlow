package com.example.orderflow.ui.theme

import org.junit.Assert.*
import org.junit.Test

class ThemePreferenceTest {
    @Test fun explicitDarkOverridesSystem() {
        assertTrue(ThemePreference.DARK.dark(false))
        assertTrue(ThemePreference.DARK.dark(true))
    }
    @Test fun explicitLightOverridesSystem() {
        assertFalse(ThemePreference.LIGHT.dark(true))
        assertFalse(ThemePreference.LIGHT.dark(false))
    }
    @Test fun missingOrInvalidPreferenceFollowsSystem() {
        listOf(null, "unknown", "").forEach {
            val theme = ThemePreference.fromStored(it)
            assertEquals(ThemePreference.SYSTEM, theme)
            assertTrue(theme.dark(true))
            assertFalse(theme.dark(false))
        }
    }
    @Test fun preferenceRoundTrip() {
        ThemePreference.entries.forEach { assertEquals(it, ThemePreference.fromStored(it.name)) }
    }
}
