package com.example.tsuki.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object AppIconManager {

    fun getCurrentIcon(context: Context): AppIconOption {
        val pm = context.packageManager
        for (option in AppIconOption.entries) {
            val component = ComponentName(context.packageName, option.aliasName)
            val state = pm.getComponentEnabledSetting(component)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return option
            }
        }
        return AppIconOption.DEFAULT
    }

    fun switchIcon(context: Context, target: AppIconOption): Boolean {
        val pm = context.packageManager
        val targets = AppIconOption.entries.map { option ->
            val component = ComponentName(context.packageName, option.aliasName)
            val state = if (option == target) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            component to state
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val settings = targets.map { (comp, state) ->
                    PackageManager.ComponentEnabledSetting(comp, state, PackageManager.DONT_KILL_APP)
                }
                pm.setComponentEnabledSettings(settings)
            } else {
                for ((comp, state) in targets) {
                    pm.setComponentEnabledSetting(comp, state, PackageManager.DONT_KILL_APP)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
