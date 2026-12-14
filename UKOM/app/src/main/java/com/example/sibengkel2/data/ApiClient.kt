package com.example.sibengkel2.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.sibengkel2.BuildConfig
import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.ConnectException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

object ApiClient {
    private val gson = Gson()
    @Volatile var onUnauthorized: (() -> Unit)? = null

    private val httpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(Interceptor { chain ->
                val original = chain.request()
                val requestBuilder = original.newBuilder()
                    .header("Accept", "application/json")
                    .header("ngrok-skip-browser-warning", "true")
                val token = TokenStore.get()
                token?.let { requestBuilder.header("Authorization", "Bearer $it") }
                val request = requestBuilder.build()
                try {
                    chain.proceed(request)
                } catch (error: IOException) {
                    logNetworkFailure(error, request.url.toString())
                    throw error
                }.also { response ->
                    if (response.code == 401 && token != null) {
                        TokenStore.clear()
                        Handler(Looper.getMainLooper()).post { onUnauthorized?.invoke() }
                    }
                }
            })
        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
            )
        }
        builder.build()
    }

    val service: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ApiService::class.java)
    }

    private fun logNetworkFailure(error: IOException, url: String) {
        if (!BuildConfig.DEBUG) return
        val kind = when {
            error.message?.contains("cleartext", ignoreCase = true) == true ->
                "CleartextTrafficNotPermitted"
            error is UnknownHostException -> "UnknownHostException"
            error is ConnectException -> "ConnectException"
            error is SocketTimeoutException -> "SocketTimeoutException"
            else -> error.javaClass.simpleName
        }
        Log.w("SiBengkelNet", "$kind while requesting $url")
    }

    fun errorFrom(json: String?): ApiError =
        runCatching { gson.fromJson(json, ApiErrorBody::class.java) }
            .getOrNull()
            ?.let { ApiError(it.message ?: "Permintaan gagal.", it.errors.orEmpty()) }
            ?: ApiError("Permintaan gagal.")
}
