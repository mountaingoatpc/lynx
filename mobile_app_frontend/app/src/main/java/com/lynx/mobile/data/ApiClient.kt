package com.lynx.mobile.data

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class ApiClient(
    private var baseUrl: String,
    private var token: String? = null,
) {
    private val authInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder().apply {
            token?.let { addHeader("Authorization", "Bearer $it") }
            addHeader("Content-Type", "application/json")
        }.build()
        chain.proceed(request)
    }

    private fun client(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun api(): LynxApi = Retrofit.Builder()
        .baseUrl("${baseUrl.trimEnd('/')}/api/")
        .client(client())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(LynxApi::class.java)

    fun update(baseUrl: String, token: String?) {
        this.baseUrl = baseUrl.trimEnd('/')
        this.token = token
    }

    fun liveKitWsUrl(): String {
        val base = baseUrl.trimEnd('/')
        // Emulator: bypass nginx and connect directly to LiveKit (avoids WS ping timeouts).
        if (base.contains("10.0.2.2")) {
            return base
                .replace(":8090", ":7880")
                .replace("https://", "wss://")
                .replace("http://", "ws://")
        }
        return when {
            base.startsWith("https://") -> base.replace("https://", "wss://") + "/livekit"
            base.startsWith("http://") -> base.replace("http://", "ws://") + "/livekit"
            else -> "ws://$base/livekit"
        }
    }
}
