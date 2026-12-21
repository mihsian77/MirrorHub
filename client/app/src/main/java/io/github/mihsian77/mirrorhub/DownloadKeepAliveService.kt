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

/** 通知栏动作回传给当前 ViewModel；服务和界面在同一进程，只保留一个下载队列。 */
object DownloadControl {
    @Volatile var onPause: (() -> Unit)? = null
    @Volatile var onCancel: (() -> Unit)? = null

    fun pause() = onPause?.invoke()
    fun cancel() = onCancel?.invoke()
}

/**
 * 下载期间的前台服务：让系统知道进程还在干活，切后台或锁屏后不优先回收。
 * 下载本身仍由 MainViewModel 的协程执行，这里只负责保活、通知栏进度和暂停/取消动作。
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
        when (intent?.action) {
            ACTION_STOP -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                DownloadControl.pause()
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                DownloadControl.cancel()
                return START_NOT_STICKY
            }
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
            description = "后台下载时显示进度、暂停与取消"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, DownloadKeepAliveService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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
            .addAction(R.drawable.ic_pause_notify, "暂停", actionIntent(ACTION_PAUSE, 11))
            .addAction(R.drawable.ic_cancel_notify, "取消", actionIntent(ACTION_CANCEL, 12))
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "downloads"
        private const val CHANNEL_DONE_ID = "downloads_done"
        private const val NOTIFICATION_ID = 1001
        private const val DONE_NOTIFICATION_ID = 1002
        private const val ACTION_START = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_START"
        private const val ACTION_UPDATE = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_UPDATE"
        private const val ACTION_STOP = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_STOP"
        private const val ACTION_PAUSE = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_PAUSE"
        private const val ACTION_CANCEL = "io.github.mihsian77.mirrorhub.action.DOWNLOAD_CANCEL"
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

        /** 下载完成后的可点击通知；通知权限被拒绝或渠道被关时静默跳过，不影响下载结果。 */
        fun notifyComplete(context: Context, name: String, verifiedDigest: Boolean) {
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_DONE_ID,
                        "下载完成",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { description = "文件下载完成与校验结果" }
                )
                val contentIntent = PendingIntent.getActivity(
                    context,
                    1,
                    Intent(context, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    ),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val text = if (verifiedDigest) "$name · SHA-256 已核对，点击查看文件" else "$name · 点击查看文件"
                val notification = NotificationCompat.Builder(context, CHANNEL_DONE_ID)
                    .setSmallIcon(R.drawable.ic_download_notify)
                    .setContentTitle("下载完成")
                    .setContentText(text)
                    .setContentIntent(contentIntent)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                manager.notify(DONE_NOTIFICATION_ID, notification)
            }
        }
    }
}