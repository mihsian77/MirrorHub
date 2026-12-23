package io.github.mihsian77.mirrorhub

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 应用更新的本地状态、通知和后台检查。
 *
 * 检查接口复用现有 GitHubApi：没填 token 时优先走支持 api 的镜像节点，最后才直连 api.github.com。
 * 同一版本只在通知真正发出去后记为已通知；通知权限没开时留到用户授权后再补发一次。
 */
object AppUpdateCenter {
    const val CHANNEL_ID = "app_updates"
    const val NOTIFICATION_ID = 1003
    const val ACTION_UPDATE = "io.github.mihsian77.mirrorhub.action.UPDATE"
    const val EXTRA_DOWNLOAD = "update_download"

    private const val PREFS = "mirrorhub_update"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_NOTIFIED = "last_notified_version"

    fun lastCheckedAt(ctx: Context): Long =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CHECK, 0L)

    fun recordChecked(ctx: Context, at: Long = System.currentTimeMillis()) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_LAST_CHECK, at).apply()
    }

    fun lastNotifiedVersion(ctx: Context): String? =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NOTIFIED, null)?.takeIf { it.isNotBlank() }

    fun markNotified(ctx: Context, version: String) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NOTIFIED, GitHubApi.normalizeVersion(version)).apply()
    }

    fun currentVersion(ctx: Context): Pair<String, Long> {
        val info = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val version = info?.versionName.orEmpty()
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            (info?.versionCode ?: 0).toLong()
        }
        return version to code
    }

    fun notificationsEnabled(ctx: Context): Boolean =
        runCatching { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }.getOrDefault(false)

    private fun ensureChannel(ctx: Context) {
        val manager = ctx.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "应用更新",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "发现 MirrorHub 新版本时提醒，点击可加速下载并安装"
            }
        )
    }

    /** 返回是否真的发出通知；权限未开或系统拒绝时返回 false，不标记去重。 */
    fun notifyAvailable(ctx: Context, update: GitHubApi.AppUpdate): Boolean {
        if (!notificationsEnabled(ctx)) return false
        return runCatching {
            ensureChannel(ctx)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val launch = Intent(ctx, MainActivity::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_DOWNLOAD, true)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val contentIntent = PendingIntent.getActivity(ctx, 21, launch, flags)
            val actionIntent = PendingIntent.getActivity(ctx, 22, Intent(launch), flags)
            val version = GitHubApi.normalizeVersion(update.version)
            val sizeText = if (update.assetSize > 0) " · ${Diagnostics.formatBytes(update.assetSize)}" else ""
            val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download_notify)
                .setContentTitle("发现新版本 v$version")
                .setContentText("点击走镜像节点加速下载，校验摘要后安装$sizeText")
                .setStyle(NotificationCompat.BigTextStyle().bigText(
                    "点击走镜像节点加速下载，下载完成后核对 SHA-256 并交给系统安装器$sizeText"
                ))
                .setContentIntent(contentIntent)
                .addAction(R.drawable.ic_download_notify, "加速下载并安装", actionIntent)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            val manager = ctx.getSystemService(NotificationManager::class.java) ?: return false
            manager.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    /** 后台 12 小时任务用：读已验签快照里的 API 节点，静默检查并通知。失败不抛给调用方。 */
    suspend fun checkInBackground(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val store = MirrorStore(ctx)
            val asset = ctx.assets.open("mirrors.json").bufferedReader().use { it.readText() }
            val cached = store.read()?.takeIf { PoolRefresh.verifySnapshot(it, store.readSignature()) }
            val snapshot = PoolRefresh.pickSnapshot(cached, asset)
            val endpoints = GitHubApi.endpointsFromMirrorsJson(snapshot)
            val update = GitHubApi.latestAppRelease(endpoints, null) ?: return@runCatching false
            val (version, _) = currentVersion(ctx)
            if (!UpdatePolicy.shouldNotify(update.version, version, lastNotifiedVersion(ctx))) {
                recordChecked(ctx)
                return@runCatching false
            }
            val sent = notifyAvailable(ctx, update)
            if (sent) {
                markNotified(ctx, update.version)
                recordChecked(ctx)
            }
            // 通知没发出去（权限被关等）就不记检查时间，回到前台时自动检查会在首页亮出更新横幅
            sent
        }.getOrDefault(false)
    }
}