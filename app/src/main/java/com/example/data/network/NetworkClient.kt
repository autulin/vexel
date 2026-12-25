package com.example.data.network

import com.squareup.moshi.Moshi
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkClient {

    const val V2EX_BASE_URL = "https://www.v2ex.com/"
    const val SOV2EX_BASE_URL = "https://www.sov2ex.com/"
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    fun createOkHttpClient(cookieJar: PersistentCookieJar): OkHttpClient {
        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val path = original.url.encodedPath
            val isApiRequest = path.startsWith("/api/")
            val isAssetRequest = path.startsWith("/_captcha") || path.startsWith("/static/")
            val req = original.newBuilder()
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .apply {
                    if (original.header("User-Agent") == null) {
                        header("User-Agent", DESKTOP_USER_AGENT)
                    }
                    if (original.header("Accept") == null) {
                        when {
                            isApiRequest -> header("Accept", "application/json, text/plain, */*")
                            !isAssetRequest -> {
                                header(
                                    "Accept",
                                    "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                                )
                                header("Upgrade-Insecure-Requests", "1")
                            }
                        }
                    }
                    if (original.header("Referer") == null && original.url.host.contains("v2ex.com")) {
                        header("Referer", V2EX_BASE_URL)
                    }
                }
                .build()
            chain.proceed(req)
        }

        return OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(headerInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun createMoshi(): Moshi = Moshi.Builder().build()

    fun createV2exApi(client: OkHttpClient, moshi: Moshi): V2exPublicApiService =
        Retrofit.Builder()
            .baseUrl(V2EX_BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(V2exPublicApiService::class.java)

    fun createSov2exApi(client: OkHttpClient, moshi: Moshi): Sov2exApiService =
        Retrofit.Builder()
            .baseUrl(SOV2EX_BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(Sov2exApiService::class.java)
}
