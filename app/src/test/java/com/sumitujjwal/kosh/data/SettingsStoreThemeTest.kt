package com.sumitujjwal.kosh.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreThemeTest {
    @Test
    fun themePreferenceDefaultsToSystemAndPersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("kosh_settings", Context.MODE_PRIVATE).edit().clear().commit()
        val store = SettingsStore(context)
        assertEquals(ThemePreference.SYSTEM, store.themePreference.value)
        store.setThemePreference(ThemePreference.DARK)
        assertEquals(ThemePreference.DARK, store.themePreference.value)
        val reloaded = SettingsStore(context)
        assertEquals(ThemePreference.DARK, reloaded.themePreference.value)
        reloaded.setThemePreference(ThemePreference.LIGHT)
        assertEquals(ThemePreference.LIGHT, SettingsStore(context).themePreference.value)
    }
}
