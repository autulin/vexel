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
    private val preferencesRepository: PreferencesRepository
) {

    companion object {
        const val UNIQUE_WORK_NAME = "v2reader_daily_checkin_work"
    }

    fun todayDateKey(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(Date())
    }

    suspend fun performDailyCheckIn(force: Boolean = false): DailyCheckInResult = withContext(Dispatchers.IO) {
        if (!cookieJar.hasAuthCookie()) {
            return@withContext DailyCheckInResult(
                success = false,
                alreadyClaimed = false,
                consecutiveDays = 0,
                message = "请先登录 V2EX 账号后再进行签到"
            )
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
            val missionReq = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}mission/daily")
                .get()
                .build()

            val (missionUrl, missionHtml) = okHttpClient.newCall(missionReq).execute().use { resp ->
                resp.request.url.toString() to resp.body?.string().orEmpty()
            }

            if (missionUrl.contains("/signin")) {
                return@withContext DailyCheckInResult(
                    success = false,
                    alreadyClaimed = false,
                    consecutiveDays = 0,
                    message = "登录会话已过期，请重新登录"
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

            val redeemReq = Request.Builder()
                .url("https://www.v2ex.com$redeemPath")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}mission/daily")
                .get()
                .build()

            val redeemHtml = okHttpClient.newCall(redeemReq).execute().use { resp ->
                resp.body?.string().orEmpty()
            }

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
