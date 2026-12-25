package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.V2ReaderApplication

class DailyCheckInWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val CHANNEL_ID = "v2reader_daily_checkin"
        private const val NOTIFICATION_ID_CHECKIN = 2026
        private const val NOTIFICATION_ID_SESSION_EXPIRED = 2027
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? V2ReaderApplication ?: return Result.failure()
        val container = app.container
        val prefs = container.preferencesRepository.getPreferences()
        if (!prefs.dailyBackgroundCheckIn) {
            return Result.success()
        }

        val session = container.preferencesRepository.getSession()
        if (!session.isLoggedIn && !container.authRepository.hasAuthCookie()) {
            return Result.success()
        }

        val checkInResult = container.dailyCheckInManager.performDailyCheckIn(force = false)
        if (checkInResult.sessionExpired) {
            showNotification(
                notificationId = NOTIFICATION_ID_SESSION_EXPIRED,
                title = "V2EX 网页登录已过期",
                contentText = "请打开 Vexel 重新通过网页登录，以继续自动签到与发帖回复"
            )
            return Result.success()
        }
        if (checkInResult.success && !checkInResult.alreadyClaimed && prefs.checkInNotifications) {
            showNotification(
                notificationId = NOTIFICATION_ID_CHECKIN,
                title = applicationContext.getString(R.string.app_name),
                contentText = checkInResult.message
            )
        }
        return if (checkInResult.success) Result.success() else Result.retry()
    }

    private fun showNotification(notificationId: Int, title: String, contentText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.checkin_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = applicationContext.getString(R.string.checkin_channel_desc)
            }
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
        }
    }
}
