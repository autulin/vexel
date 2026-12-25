package com.example.data.repository

import com.example.data.local.PreferencesRepository
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.UserSession
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import com.example.data.network.V2exHtmlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class V2exAuthRepository(
    private val okHttpClient: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val preferencesRepository: PreferencesRepository,
    private val webViewUserAgentProvider: () -> String? = { null }
) {

    val sessionFlow: Flow<UserSession> = preferencesRepository.sessionFlow
    val sessionExpiryFlow: Flow<SessionExpiryNotice?> = preferencesRepository.sessionExpiryFlow

    fun hasAuthCookie(): Boolean = cookieJar.hasAuthCookie()

    suspend fun syncSessionFromWebView(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            cookieJar.importFromWebView("https://www.v2ex.com", force = true)
            val session = refreshSession().getOrThrow()
            if (!session.isLoggedIn) {
                throw IllegalStateException("尚未检测到有效登录状态，请在网页内完成登录与两步验证")
            }
            session
        }
    }

    suspend fun verifySessionHealth(): Boolean = withContext(Dispatchers.IO) {
        val storedSession = preferencesRepository.getSession()
        if (!storedSession.isLoggedIn) return@withContext false

        // First verify the auth cookie locally (try syncing from WebView before declaring expiry).
        if (!cookieJar.hasAuthCookie()) {
            cookieJar.importFromWebView("https://www.v2ex.com")
            if (!cookieJar.hasAuthCookie()) {
                reportSessionExpired("本地登录凭证已过期")
                return@withContext false
            }
        }

        // Verify live session against V2EX; never false-alarm on offline/network errors or Cloudflare.
        val probe = runCatching { fetchHomeHtml() }.getOrNull() ?: return@withContext true
        if (V2exHtmlParser.isCloudflareChallenge(probe.code, probe.html)) {
            return@withContext true
        }

        val parsed = V2exHtmlParser.parseUserSession(probe.html)
        if (parsed != null && parsed.isLoggedIn) {
            preferencesRepository.saveUserSession(parsed)
            return@withContext true
        }

        if (probe.finalUrl.contains("/signin") ||
            probe.finalUrl.contains("/2fa") ||
            V2exHtmlParser.isHtmlExplicitlyLoggedOut(probe.html)
        ) {
            // Try syncing WebView cookies once in case WebView has a newer session.
            if (cookieJar.importFromWebView("https://www.v2ex.com")) {
                val retry = runCatching { fetchHomeHtml() }.getOrNull() ?: return@withContext true
                if (V2exHtmlParser.isCloudflareChallenge(retry.code, retry.html)) {
                    return@withContext true
                }
                val retrySession = V2exHtmlParser.parseUserSession(retry.html)
                if (retrySession != null && retrySession.isLoggedIn) {
                    preferencesRepository.saveUserSession(retrySession)
                    return@withContext true
                }
            }
            reportSessionExpired("V2EX 网页登录已失效")
            return@withContext false
        }

        true
    }

    suspend fun refreshSession(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val probe = fetchHomeHtml()
            val session = V2exHtmlParser.parseUserSession(probe.html)
            if (session != null && session.isLoggedIn) {
                preferencesRepository.saveUserSession(session)
                session
            } else {
                UserSession(isLoggedIn = false)
            }
        }
    }

    suspend fun reportSessionExpired(reason: String) = withContext(Dispatchers.IO) {
        val currentSession = preferencesRepository.getSession()
        if (currentSession.isLoggedIn) {
            preferencesRepository.markSessionExpired(
                username = currentSession.username,
                reason = reason
            )
        }
    }

    suspend fun dismissSessionExpiryNotice() = withContext(Dispatchers.IO) {
        preferencesRepository.clearSessionExpired()
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        cookieJar.clearAll()
        preferencesRepository.clearUserSession()
    }

    private data class HomeProbe(
        val code: Int,
        val finalUrl: String,
        val html: String
    )

    private fun fetchHomeHtml(): HomeProbe {
        val initialUa = if (cookieJar.hasCloudflareClearance()) {
            webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        var probe = executeHomeRequest(initialUa)
        val needsFallback = V2exHtmlParser.isCloudflareChallenge(probe.code, probe.html) ||
            V2exHtmlParser.parseUserSession(probe.html) == null
        if (needsFallback) {
            val webUa = webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
            if (webUa != null) {
                val altUa = if (initialUa == null) webUa else null
                val fallback = executeHomeRequest(altUa)
                if (!V2exHtmlParser.isCloudflareChallenge(fallback.code, fallback.html) &&
                    (V2exHtmlParser.parseUserSession(fallback.html) != null ||
                        V2exHtmlParser.isCloudflareChallenge(probe.code, probe.html))
                ) {
                    probe = fallback
                }
            }
        }
        return probe
    }

    private fun executeHomeRequest(userAgent: String?): HomeProbe {
        val builder = Request.Builder()
            .url(NetworkClient.V2EX_BASE_URL)
            .get()
        if (!userAgent.isNullOrBlank()) {
            builder.header("User-Agent", userAgent)
        }
        return okHttpClient.newCall(builder.build()).execute().use { resp ->
            HomeProbe(
                code = resp.code,
                finalUrl = resp.request.url.toString(),
                html = resp.body?.string().orEmpty()
            )
        }
    }
}
