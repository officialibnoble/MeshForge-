package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "meshforge_theme")

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System"),
}

enum class SurfaceStyle(val label: String) {
    OBSIDIAN("Obsidian"),
    CARBON("OLED Carbon"),
    GRAPHITE("Warm Slate"),
}

enum class AccentPreset(val label: String, val hex: Long) {
    CYAN("Cyan", 0xFF22D3EE),
    AMBER("Amber", 0xFFF59E0B),
    EMERALD("Emerald", 0xFF10B981),
    COBALT("Cobalt", 0xFF3B82F6),
    CORAL("Coral", 0xFFF43F5E),
    VIOLET("Violet", 0xFFA855F7),
}

enum class CornerStyle(val label: String, val smallDp: Int, val mediumDp: Int, val largeDp: Int) {
    SHARP("Sharp", 4, 6, 10),
    BALANCED("Studio", 10, 14, 18),
    ROUNDED("Soft", 14, 20, 26),
}

data class AppThemeConfig(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.OBSIDIAN,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val useCustomHue: Boolean = false,
    val customHue: Float = 188f, // 0..360
    val cornerStyle: CornerStyle = CornerStyle.BALANCED,
)

class ThemePreferences(private val context: Context) {
    private object Keys {
        val MODE = stringPreferencesKey("theme_mode")
        val SURFACE = stringPreferencesKey("surface_style")
        val ACCENT = stringPreferencesKey("accent_preset")
        val USE_CUSTOM_HUE = booleanPreferencesKey("use_custom_hue")
        val CUSTOM_HUE = floatPreferencesKey("custom_hue")
        val CORNERS = stringPreferencesKey("corner_style")
    }

    val themeFlow: Flow<AppThemeConfig> = context.themeDataStore.data.map { prefs ->
        AppThemeConfig(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
            surfaceStyle = runCatching { SurfaceStyle.valueOf(prefs[Keys.SURFACE] ?: "") }.getOrDefault(SurfaceStyle.OBSIDIAN),
            accentPreset = runCatching { AccentPreset.valueOf(prefs[Keys.ACCENT] ?: "") }.getOrDefault(AccentPreset.CYAN),
            useCustomHue = prefs[Keys.USE_CUSTOM_HUE] ?: false,
            customHue = prefs[Keys.CUSTOM_HUE] ?: 188f,
            cornerStyle = runCatching { CornerStyle.valueOf(prefs[Keys.CORNERS] ?: "") }.getOrDefault(CornerStyle.BALANCED),
        )
    }

    suspend fun update(transform: (AppThemeConfig) -> AppThemeConfig) {
        context.themeDataStore.edit { prefs ->
            val current = AppThemeConfig(
                themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.MODE] ?: "") }.getOrDefault(ThemeMode.DARK),
                surfaceStyle = runCatching { SurfaceStyle.valueOf(prefs[Keys.SURFACE] ?: "") }.getOrDefault(SurfaceStyle.OBSIDIAN),
                accentPreset = runCatching { AccentPreset.valueOf(prefs[Keys.ACCENT] ?: "") }.getOrDefault(AccentPreset.CYAN),
                useCustomHue = prefs[Keys.USE_CUSTOM_HUE] ?: false,
                customHue = prefs[Keys.CUSTOM_HUE] ?: 188f,
                cornerStyle = runCatching { CornerStyle.valueOf(prefs[Keys.CORNERS] ?: "") }.getOrDefault(CornerStyle.BALANCED),
            )
            val next = transform(current)
            prefs[Keys.MODE] = next.themeMode.name
            prefs[Keys.SURFACE] = next.surfaceStyle.name
            prefs[Keys.ACCENT] = next.accentPreset.name
            prefs[Keys.USE_CUSTOM_HUE] = next.useCustomHue
            prefs[Keys.CUSTOM_HUE] = next.customHue
            prefs[Keys.CORNERS] = next.cornerStyle.name
        }
    }
}
