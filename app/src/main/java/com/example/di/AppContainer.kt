package com.example.di

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import com.example.data.repository.DailyCheckInManager
import com.example.data.repository.SearchRepository
import com.example.data.repository.V2exAuthRepository
import com.example.data.repository.V2exTopicRepository

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val cookieJar: PersistentCookieJar = PersistentCookieJar(preferencesRepository)
    val okHttpClient = NetworkClient.createOkHttpClient(cookieJar)
    private val moshi = NetworkClient.createMoshi()
    private val v2exPublicApi = NetworkClient.createV2exApi(okHttpClient, moshi)
    private val sov2exApi = NetworkClient.createSov2exApi(okHttpClient, moshi)

    val authRepository: V2exAuthRepository = V2exAuthRepository(
        okHttpClient = okHttpClient,
        cookieJar = cookieJar,
        preferencesRepository = preferencesRepository
    )

    val topicRepository: V2exTopicRepository = V2exTopicRepository(
        okHttpClient = okHttpClient,
        publicApi = v2exPublicApi,
        topicCacheDao = database.topicCacheDao(),
        historyDao = database.historyDao(),
        favoriteNodeDao = database.favoriteNodeDao()
    )

    val searchRepository: SearchRepository = SearchRepository(
        sov2exApi = sov2exApi,
        topicRepository = topicRepository,
        historyDao = database.historyDao()
    )

    val dailyCheckInManager: DailyCheckInManager = DailyCheckInManager(
        context = appContext,
        okHttpClient = okHttpClient,
        cookieJar = cookieJar,
        preferencesRepository = preferencesRepository
    )
}
