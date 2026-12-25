package com.example.tsuki.di

import org.koin.core.context.GlobalContext

internal inline fun <reified T : Any> koinGet(): T = GlobalContext.get().get()

internal inline fun <reified T : Any> koinGetOrNull(): T? =
    GlobalContext.getOrNull()?.getOrNull()
