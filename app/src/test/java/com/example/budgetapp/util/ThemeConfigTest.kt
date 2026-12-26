package com.example.budgetapp.util

import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class ThemeConfigTest {
    @Test
    fun unsetThemeDefaultsToMiuix() {
        assertEquals(ThemeConfig.THEME_MODE_MIUIX, ThemeConfig.resolveThemeMode(preferences(null)))
    }

    @Test
    fun savedThemeOverridesTheDefault() {
        val cases = listOf(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to ThemeConfig.MIUIX_COLOR_SYSTEM,
            AppCompatDelegate.MODE_NIGHT_NO to ThemeConfig.MIUIX_COLOR_LIGHT,
            AppCompatDelegate.MODE_NIGHT_YES to ThemeConfig.MIUIX_COLOR_DARK,
            ThemeConfig.THEME_MODE_CUSTOM_BG to ThemeConfig.MIUIX_COLOR_SYSTEM,
            ThemeConfig.THEME_MODE_MIUIX to null
        )
        for ((theme, expectedColorMode) in cases) {
            val prefs = InMemorySharedPreferences(theme)
            assertEquals(ThemeConfig.THEME_MODE_MIUIX, ThemeConfig.resolveThemeMode(prefs))
            assertEquals(ThemeConfig.THEME_MODE_MIUIX, prefs.ints[ThemeConfig.KEY_THEME_MODE])
            if (expectedColorMode != null) {
                assertEquals(expectedColorMode, prefs.ints[ThemeConfig.KEY_MIUIX_COLOR_MODE])
            }
        }
    }

    private fun preferences(savedMode: Int?): SharedPreferences {
        return InMemorySharedPreferences(savedMode)
    }

    private class InMemorySharedPreferences(savedMode: Int?) : SharedPreferences by proxyOf() {
        val ints = mutableMapOf<String, Int>().apply {
            if (savedMode != null) put(ThemeConfig.KEY_THEME_MODE, savedMode)
        }
        val strings = mutableMapOf<String, String>()
        val booleans = mutableMapOf<String, Boolean>()

        override fun getInt(key: String?, defValue: Int): Int = ints[key] ?: defValue
        override fun getString(key: String?, defValue: String?): String? = strings[key] ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = booleans[key] ?: defValue
        override fun contains(key: String?): Boolean =
            ints.containsKey(key) || strings.containsKey(key) || booleans.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor by proxyOf() {
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
                if (key != null) ints[key] = value
                return this
            }

            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                if (key != null) {
                    if (value == null) strings.remove(key) else strings[key] = value
                }
                return this
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
                if (key != null) booleans[key] = value
                return this
            }

            override fun apply() {}
            override fun commit(): Boolean = true
        }
    }

    private companion object {
        inline fun <reified T> proxyOf(): T {
            val type = T::class.java
            return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
                error("Unexpected call: ${method.name}")
            } as T
        }
    }
}
