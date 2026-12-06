package com.example.tsuki.ui.player.subtitle

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.subtitleDataStore by preferencesDataStore(
    name = "tsuki_subtitle_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() })
)

class SubtitlePreferences(private val context: Context) {

    companion object {
        private val KEY_FONT_SIZE_SP = floatPreferencesKey("subtitle_font_size_sp")
        private val KEY_BOTTOM_PADDING_DP = floatPreferencesKey("subtitle_bottom_padding_dp")
        private val KEY_BACKGROUND_ALPHA = floatPreferencesKey("subtitle_background_alpha")

        const val DEFAULT_FONT_SIZE_SP = 14f
        const val DEFAULT_BOTTOM_PADDING_DP = 48f
        const val DEFAULT_BACKGROUND_ALPHA = 0.6f
    }

    val styleFlow: Flow<SubtitleStyle> = context.subtitleDataStore.data.map { prefs ->
        SubtitleStyle(
            fontSizeSp = prefs[KEY_FONT_SIZE_SP] ?: DEFAULT_FONT_SIZE_SP,
            bottomPaddingDp = prefs[KEY_BOTTOM_PADDING_DP] ?: DEFAULT_BOTTOM_PADDING_DP,
            backgroundAlpha = prefs[KEY_BACKGROUND_ALPHA] ?: DEFAULT_BACKGROUND_ALPHA
        )
    }

    suspend fun updateStyle(style: SubtitleStyle) {
        context.subtitleDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE_SP] = style.fontSizeSp
            prefs[KEY_BOTTOM_PADDING_DP] = style.bottomPaddingDp
            prefs[KEY_BACKGROUND_ALPHA] = style.backgroundAlpha
        }
    }

    suspend fun updateFontSize(fontSizeSp: Float) {
        context.subtitleDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE_SP] = fontSizeSp
        }
    }

    suspend fun updateBottomPadding(bottomPaddingDp: Float) {
        context.subtitleDataStore.edit { prefs ->
            prefs[KEY_BOTTOM_PADDING_DP] = bottomPaddingDp
        }
    }

    suspend fun updateBackgroundAlpha(alpha: Float) {
        context.subtitleDataStore.edit { prefs ->
            prefs[KEY_BACKGROUND_ALPHA] = alpha
        }
    }

    suspend fun resetToDefault() {
        context.subtitleDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE_SP] = DEFAULT_FONT_SIZE_SP
            prefs[KEY_BOTTOM_PADDING_DP] = DEFAULT_BOTTOM_PADDING_DP
            prefs[KEY_BACKGROUND_ALPHA] = DEFAULT_BACKGROUND_ALPHA
        }
    }
}
