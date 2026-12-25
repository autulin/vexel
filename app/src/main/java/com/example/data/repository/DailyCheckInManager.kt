package com.example.data.repository

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.PreferencesRepository
import com.example.data.model.DailyCheckInResult
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import com.example.data.network.V2exHtmlParser
import com.example.worker.DailyCheckInWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DailyCheckInManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val preferencesRepository: PreferencesRepository,
    private val webViewUserAgentProvider: () -> String? = { null },
    private val onSessionExpired: (suspend (String) -> Unit)? = null
) {

    companion object {
        const val UNIQUE_WORK_NAME = "v2reader_daily_checkin_work"
    }

    fun todayDateKey(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(Date())
    }

    private fun executeGet(url: String, referer: String? = null, userAgent: String? = null): Triple<Int, String, String> {
        val builder = Request.Builder().url(url).get()
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        if (!userAgent.isNullOrBlank()) builder.header("User-Agent", userAgent)
        return okHttpClient.newCall(builder.build()).execute().use { resp ->
            Triple(resp.code, resp.request.url.toString(), resp.body?.string().orEmpty())
        }
    }

    private fun executeGetWithFallback(url: String, referer: String? = null): Triple<Int, String, String> {
        val initialUa = if (cookieJar.hasCloudflareClearance()) {
            webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        var res = executeGet(url, referer, initialUa)
        if (V2exHtmlParser.isCloudflareChallenge(res.first, res.third)) {
            cookieJar.importFromWebView()
            val webUa = webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
            if (webUa != null) {
                val altUa = if (initialUa == null) webUa else null
                val retry = executeGet(url, referer, altUa)
                if (!V2exHtmlParser.isCloudflareChallenge(retry.first, retry.third)) {
                    return retry
                }
                res = retry
            }
        }
        return res
    }

    suspend fun performDailyCheckIn(force: Boolean = false): DailyCheckInResult = withContext(Dispatchers.IO) {
        if (!cookieJar.hasAuthCookie()) {
            cookieJar.importFromWebView()
            if (!cookieJar.hasAuthCookie()) {
                val storedSession = preferencesRepository.getSession()
                if (storedSession.isLoggedIn) {
                    onSessionExpired?.invoke("本地登录凭证已过期")
                    return@withContext DailyCheckInResult(
                        success = false,
                        alreadyClaimed = false,
                        consecutiveDays = 0,
                        message = "网页登录已过期，请重新登录",
                        sessionExpired = true
                    )
                }
                return@withContext DailyCheckInResult(
                    success = false,
                    alreadyClaimed = false,
                    consecutiveDays = 0,
                    message = "请先登录 V2EX 账号后再进行签到"
                )
            }
        }

        val today = todayDateKey()
        val prefs = preferencesRepository.getPreferences()
        if (!force && prefs.lastCheckInDate == today) {
            return@withContext DailyCheckInResult(
                success = true,
                alreadyClaimed = true,
                consecutiveDays = 0,
                message = prefs.lastCheckInSummary.ifBlank { "今日登录奖励已领取" }
            )
        }

        try {
            var (code, missionUrl, missionHtml) = executeGetWithFallback("${NetworkClient.V2EX_BASE_URL}mission/daily")

            if (V2exHtmlParser.isCloudflareChallenge(code, missionHtml)) {
                return@withContext DailyCheckInResult(
                    success = false,
                    alreadyClaimed = false,
                    consecutiveDays = 0,
                    message = "触发了 Cloudflare 验证，请打开网页登录页同步验证后再试"
                )
            }

            if (missionUrl.contains("/signin") ||
                missionUrl.contains("/2fa") ||
                V2exHtmlParser.isHtmlExplicitlyLoggedOut(missionHtml)
            ) {
                if (cookieJar.importFromWebView()) {
                    val retry = executeGetWithFallback("${NetworkClient.V2EX_BASE_URL}mission/daily")
                    code = retry.first
                    missionUrl = retry.second
                    missionHtml = retry.third
                }
            }

            if (missionUrl.contains("/signin") ||
                missionUrl.contains("/2fa") ||
                V2exHtmlParser.isHtmlExplicitlyLoggedOut(missionHtml)
            ) {
                onSessionExpired?.invoke("每日签到时检测到网页登录已过期")
                return@withContext DailyCheckInResult(
                    success = false,
                    alreadyClaimed = false,
                    consecutiveDays = 0,
                    message = "网页登录已过期，请重新登录",
                    sessionExpired = true
                )
            }

            val parsed = V2exHtmlParser.parseDailyMission(missionHtml)
            if (parsed.alreadyClaimed) {
                val summary = parsed.statusText
                preferencesRepository.saveCheckInStatus(today, summary, parsed.consecutiveDays)
                return@withContext DailyCheckInResult(
                    success = true,
                    alreadyClaimed = true,
                    consecutiveDays = parsed.consecutiveDays,
                    message = summary
                )
            }

            val redeemPath = parsed.redeemPath
            if (redeemPath.isNullOrBlank()) {
                return@withContext DailyCheckInResult(
                    success = false,
                    alreadyClaimed = false,
                    consecutiveDays = parsed.consecutiveDays,
                    message = "暂未找到今日签到入口，请稍后重试"
                )
            }

            val (_, _, redeemHtml) = executeGetWithFallback(
                url = "https://www.v2ex.com$redeemPath",
                referer = "${NetworkClient.V2EX_BASE_URL}mission/daily"
            )

            val afterParsed = V2exHtmlParser.parseDailyMission(redeemHtml)
            val days = maxOf(afterParsed.consecutiveDays, parsed.consecutiveDays)
            val claimed = afterParsed.alreadyClaimed || redeemHtml.contains("已成功领取")
            val message = if (claimed) {
                if (days > 0) "签到成功 · 已连续登录 $days 天" else "每日登录奖励领取成功"
            } else {
                V2exHtmlParser.parseProblemMessage(redeemHtml) ?: "签到请求已发送，请稍后确认状态"
            }

            if (claimed) {
                preferencesRepository.saveCheckInStatus(today, message, days)
            }

            DailyCheckInResult(
                success = claimed,
                alreadyClaimed = false,
                consecutiveDays = days,
                message = message
            )
        } catch (e: Exception) {
            DailyCheckInResult(
                success = false,
                alreadyClaimed = false,
                consecutiveDays = 0,
                message = "自动签到失败：${e.message ?: "网络连接异常"}"
            )
        }
    }

    fun syncBackgroundSchedule(enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<DailyCheckInWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
