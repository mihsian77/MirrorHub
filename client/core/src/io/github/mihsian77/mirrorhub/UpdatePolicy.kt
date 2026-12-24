package io.github.mihsian77.mirrorhub

/**
 * 自动更新检查与通知去重的纯逻辑，和 Android 的 SharedPreferences / 通知服务分开，方便单测。
 */
object UpdatePolicy {
    /** 启动静默检查的最小间隔：6 小时 */
    const val AUTO_CHECK_INTERVAL_MS: Long = 6L * 60 * 60 * 1000

    fun shouldAutoCheck(lastCheckedAt: Long?, now: Long, intervalMs: Long = AUTO_CHECK_INTERVAL_MS): Boolean {
        if (intervalMs <= 0) return true
        val last = lastCheckedAt ?: 0L
        if (last <= 0L) return true
        // 用户把系统时间调早时，按已到期处理，避免自动检查被旧时间戳长期卡住
        if (now < last) return true
        return now - last >= intervalMs
    }

    /** 当前版本小于远端版本，且这一版还没通知过。 */
    fun shouldNotify(remoteVersion: String?, currentVersion: String?, lastNotifiedVersion: String?): Boolean {
        if (!GitHubApi.isNewerVersion(remoteVersion, currentVersion)) return false
        val remote = GitHubApi.normalizeVersion(remoteVersion.orEmpty())
        val notified = GitHubApi.normalizeVersion(lastNotifiedVersion.orEmpty())
        return remote.isNotEmpty() && remote != notified
    }

    /** 更新包必须有可用的 SHA-256 摘要才允许应用内一键下载安装；缺摘要时只提示去 GitHub 手动下载。 */
    fun canAutoInstall(update: GitHubApi.AppUpdate): Boolean =
        FileHash.normalizeSha256(update.digest) != null
}