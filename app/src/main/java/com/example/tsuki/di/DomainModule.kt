package com.example.tsuki.di

import org.koin.dsl.module

val domainModule = module {
    single<() -> Long> { System::currentTimeMillis }
}
