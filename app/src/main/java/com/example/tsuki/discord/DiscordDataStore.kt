package com.example.tsuki.discord

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

internal val Context.discordDataStore: DataStore<Preferences> by preferencesDataStore(name = "tsuki_discord_rpc")
