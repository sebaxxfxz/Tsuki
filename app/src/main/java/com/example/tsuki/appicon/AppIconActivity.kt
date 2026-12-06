package com.example.tsuki.appicon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.DarkModeSetting
import com.example.tsuki.ui.theme.TSukiTheme

class AppIconActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val appearancePrefs = remember { AppearancePreferences(this@AppIconActivity) }
            val darkModeSetting by appearancePrefs.darkMode.collectAsStateWithLifecycle(initialValue = DarkModeSetting.SYSTEM)
            val pureBlack by appearancePrefs.pureBlack.collectAsStateWithLifecycle(initialValue = false)
            val isSystemDark = isSystemInDarkTheme()
            val darkTheme = when (darkModeSetting) {
                DarkModeSetting.LIGHT -> false
                DarkModeSetting.DARK -> true
                else -> isSystemDark
            }
            TSukiTheme(darkTheme = darkTheme, pureBlack = pureBlack) {
                AppIconScreen(onBack = { finish() })
            }
        }
    }
}
