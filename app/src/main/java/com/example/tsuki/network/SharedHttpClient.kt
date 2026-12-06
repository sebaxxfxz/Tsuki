package com.example.tsuki.network

import okhttp3.OkHttpClient

object SharedHttpClient {
    val base: OkHttpClient by lazy {
        OkHttpClient.Builder().build()
    }

    fun newBuilder(): OkHttpClient.Builder = base.newBuilder()
}
