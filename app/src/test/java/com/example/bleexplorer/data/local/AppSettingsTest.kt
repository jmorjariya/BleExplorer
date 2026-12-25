package com.example.bleexplorer.data.local

import org.junit.Assert.assertFalse
import org.junit.Test

/** Defaults a new install starts with. */
class AppSettingsTest {

    /** Verifies: the app shows its own palette unless the user chooses wallpaper colours. */
    @Test
    fun brandPaletteIsTheDefault() {
        assertFalse(AppSettings().dynamicColor)
    }
}
