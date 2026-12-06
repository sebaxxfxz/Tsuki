package com.example.tsuki.appicon

import androidx.annotation.DrawableRes
import com.example.tsuki.R

enum class AppIconOption(
    val id: String,
    val title: String,
    val description: String,
    val aliasName: String,
    @DrawableRes val iconRes: Int,
    val isDefault: Boolean = false
) {
    DEFAULT(
        id = "default",
        title = "TSuki Original",
        description = "Icono oficial predeterminado de TSuki",
        aliasName = "com.example.tsuki.appicon.MainActivityDefault",
        iconRes = R.mipmap.ic_launcher,
        isDefault = true
    ),
    MIDNIGHT(
        id = "midnight",
        title = "TSuki Medianoche",
        description = "Fondo oscuro profundo con resplandor cian eléctrico",
        aliasName = "com.example.tsuki.appicon.MainActivityMidnight",
        iconRes = R.drawable.tsuki_icon_midnight
    ),
    SAKURA(
        id = "sakura",
        title = "TSuki Sakura",
        description = "Estética cálida floral inspirada en flor de cerezo",
        aliasName = "com.example.tsuki.appicon.MainActivitySakura",
        iconRes = R.drawable.tsuki_icon_sakura
    );

    companion object {
        fun fromId(id: String): AppIconOption =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
