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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val cookieJar: PersistentCookieJar = PersistentCookieJar(preferencesRepository)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedWebViewUserAgent: String? = null

    init {
        ioScope.launch {
            cachedWebViewUserAgent = preferencesRepository.loadWebViewUserAgent()
        }
    }

    fun updateWebViewUserAgent(userAgent: String?) {
        cookieJar.markWebViewActive()
        if (!userAgent.isNullOrBlank()) {
            cachedWebViewUserAgent = userAgent
            ioScope.launch {
                preferencesRepository.saveWebViewUserAgent(userAgent)
            }
        }
    }

    val webViewUserAgentProvider: () -> String? = { cachedWebViewUserAgent }

    val okHttpClient = NetworkClient.createOkHttpClient(cookieJar)
    private val moshi = NetworkClient.createMoshi()
    private val v2exPublicApi = NetworkClient.createV2exApi(okHttpClient, moshi)
    private val sov2exApi = NetworkClient.createSov2exApi(okHttpClient, moshi)

    val authRepository: V2exAuthRepository = V2exAuthRepository(
        okHttpClient = okHttpClient,
        cookieJar = cookieJar,
        preferencesRepository = preferencesRepository,
        webViewUserAgentProvider = webViewUserAgentProvider
    )

    val topicRepository: V2exTopicRepository = V2exTopicRepository(
        okHttpClient = okHttpClient,
        cookieJar = cookieJar,
        publicApi = v2exPublicApi,
        topicCacheDao = database.topicCacheDao(),
        historyDao = database.historyDao(),
        favoriteNodeDao = database.favoriteNodeDao(),
        webViewUserAgentProvider = webViewUserAgentProvider,
        onSessionExpired = { reason -> authRepository.reportSessionExpired(reason) }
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
        preferencesRepository = preferencesRepository,
        webViewUserAgentProvider = webViewUserAgentProvider,
        onSessionExpired = { reason -> authRepository.reportSessionExpired(reason) }
    )
}
