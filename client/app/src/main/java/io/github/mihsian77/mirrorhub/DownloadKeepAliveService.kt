package io.github.mihsian77.mirrorhub

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * 下载期间的前台服务：让系统知道进程还在干活，切后台或锁屏后不优先回收。
 * 下载本身仍由 MainViewModel 的协程执行，这里只负责保活和通知栏进度。
 */
class DownloadKeepAliveService : Service() {

    private var fileName: String = "文件"
    private var bytes: Long = 0L
    private var total: Long? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        intent?.getStringExtra(EXTRA_NAME)?.takeIf { it.isNotBlank() }?.let { fileName = it }
        intent?.getLongExtra(EXTRA_BYTES, Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE }?.let { bytes = it }
        intent?.getLongExtra(EXTRA_TOTAL, Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE }?.let {
            total = it.takeIf { value -> value > 0 }
        }
        val notification = buildNotification()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "下载进度",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "后台下载时显示进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val knownTotal = total?.takeIf { it > 0 }
        val percent = knownTotal?.let { ((bytes * 100) / it).coerceIn(0, 100).toInt() }
        val progressText = if (knownTotal != null) {
            "${Formatter.formatFileSize(this, bytes)} / ${Formatter.formatFileSize(this, knownTotal)} · ${percent ?: 0}%"
        } else {
            "已下载 ${Formatter.formatFileSize(this, bytes)}"
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notify)
            .setContentTitle("正在下载 $fileName")
            .setContentText(progressText)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent ?: 0, knownTotal == null)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_START"
        private const val ACTION_UPDATE = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_UPDATE"
        private const val ACTION_STOP = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_STOP"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_BYTES = "bytes"
        private const val EXTRA_TOTAL = "total"

        fun start(context: Context, name: String) {
            val intent = Intent(context, DownloadKeepAliveService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_NAME, name)
                .putExtra(EXTRA_BYTES, 0L)
                .putExtra(EXTRA_TOTAL, -1L)
            ContextCompat.startForegroundService(context, intent)
        }

        fun update(context: Context, name: String, bytes: Long, total: Long?) {
            val intent = Intent(context, DownloadKeepAliveService::class.java)
                .setAction(ACTION_UPDATE)
                .putExtra(EXTRA_NAME, name)
                .putExtra(EXTRA_BYTES, bytes)
                .putExtra(EXTRA_TOTAL, total ?: -1L)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, DownloadKeepAliveService::class.java).setAction(ACTION_STOP))
            }
        }
    }
}
