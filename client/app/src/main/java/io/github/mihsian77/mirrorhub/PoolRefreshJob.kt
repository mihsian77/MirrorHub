package io.github.mihsian77.mirrorhub

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * 节点快照的后台定时刷新。
 *
 * 用系统 JobScheduler 而不是 WorkManager：本地离线缓存里只有 work-runtime 2.11.2，
 * 它要求 compileSdk 35 + AGP 8.6，当前工程是 compileSdk 34 + AGP 8.5.2，没必要为了一个周期任务抬 SDK。
 * JobInfo.setPersisted 需要 RECEIVE_BOOT_COMPLETED，重启后由系统恢复。
 *
 * 登记结果、失败原因和最近一次运行结果都落到 SharedPreferences：
 * 之前 runCatching 把异常吞掉、也不看 schedule() 返回值，界面只能写死「后台每 12 小时刷新」，
 * 真机上任务没挂上时完全看不出来。现在登记失败会明确记录并尝试退到非持久任务。
 */
object PoolRefreshScheduler {
    private const val TAG = "MirrorHubJob"
    private const val PREFS = "mirrorhub"
    private const val KEY_REGISTERED = "refresh_registered"
    private const val KEY_SCHEDULED_AT = "refresh_scheduled_at"
    private const val KEY_NEXT_AT = "refresh_next_at"
    private const val KEY_LAST_RUN_AT = "refresh_last_run_at"
    private const val KEY_LAST_RESULT = "refresh_last_result"
    private const val KEY_ERROR = "refresh_error"

    const val JOB_ID = 0x4d48
    val INTERVAL_HOURS: Long = PoolRefresh.TTL_HOURS.toLong()

    fun schedule(ctx: Context): Boolean {
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        if (scheduler == null) {
            recordFailure(prefs, now, "系统没有可用的 JobScheduler")
            return false
        }
        val pending = runCatching { scheduler.getPendingJob(JOB_ID) }
            .onFailure { Log.w(TAG, "getPendingJob failed", it) }
            .getOrNull()
        if (pending != null) {
            val next = prefs.getLong(KEY_NEXT_AT, 0L).takeIf { it > now }
                ?: (now + TimeUnit.HOURS.toMillis(INTERVAL_HOURS))
            prefs.edit()
                .putBoolean(KEY_REGISTERED, true)
                .putLong(KEY_SCHEDULED_AT, prefs.getLong(KEY_SCHEDULED_AT, 0L).takeIf { it > 0 } ?: now)
                .putLong(KEY_NEXT_AT, next)
                .remove(KEY_ERROR)
                .apply()
            Log.i(TAG, "periodic refresh already scheduled, job=$JOB_ID next=$next")
            return true
        }

        val persisted = trySchedule(app, scheduler, persisted = true)
        val fallback = if (!persisted.ok) trySchedule(app, scheduler, persisted = false) else persisted
        if (fallback.ok) {
            prefs.edit()
                .putBoolean(KEY_REGISTERED, true)
                .putLong(KEY_SCHEDULED_AT, now)
                .putLong(KEY_NEXT_AT, now + TimeUnit.HOURS.toMillis(INTERVAL_HOURS))
                .putString(KEY_ERROR, if (persisted.ok) "" else "持久任务登记失败（${persisted.detail}），已改为非持久任务；重启后不自动恢复")
                .apply()
            Log.i(TAG, "periodic refresh scheduled job=$JOB_ID persisted=${persisted.ok} intervalHours=$INTERVAL_HOURS")
            return true
        } else {
            val detail = "持久=${persisted.detail}; 非持久=${fallback.detail}"
            recordFailure(prefs, now, detail)
            return false
        }
    }

    private data class Attempt(val ok: Boolean, val detail: String)

    private fun trySchedule(app: Context, scheduler: JobScheduler, persisted: Boolean): Attempt {
        return try {
            val job = JobInfo.Builder(JOB_ID, ComponentName(app, PoolRefreshJobService::class.java))
                .setPeriodic(TimeUnit.HOURS.toMillis(INTERVAL_HOURS))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(persisted)
                .build()
            val result = scheduler.schedule(job)
            if (result == JobScheduler.RESULT_SUCCESS) Attempt(true, "RESULT_SUCCESS")
            else Attempt(false, "schedule()=$result")
        } catch (e: Exception) {
            Log.w(TAG, "schedule persisted=$persisted failed", e)
            Attempt(false, "${e.javaClass.simpleName}: ${e.message.orEmpty()}".trim())
        }
    }

    private fun recordFailure(prefs: android.content.SharedPreferences, now: Long, detail: String) {
        prefs.edit()
            .putBoolean(KEY_REGISTERED, false)
            .putLong(KEY_SCHEDULED_AT, now)
            .putString(KEY_ERROR, detail)
            .apply()
        Log.w(TAG, "periodic refresh schedule failed: $detail")
    }

    internal fun recordRun(ctx: Context, result: String, nextAt: Long) {
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_LAST_RUN_AT, System.currentTimeMillis())
            .putString(KEY_LAST_RESULT, result)
            .putLong(KEY_NEXT_AT, nextAt)
            .apply()
        Log.i(TAG, "refresh job finished: $result")
    }

    fun status(ctx: Context): RefreshStatus {
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val registered = if (prefs.contains(KEY_REGISTERED)) prefs.getBoolean(KEY_REGISTERED, false) else null
        return RefreshStatus(
            registered = registered,
            scheduledAt = prefs.getLong(KEY_SCHEDULED_AT, 0L).takeIf { it > 0 },
            nextAt = prefs.getLong(KEY_NEXT_AT, 0L).takeIf { it > 0 },
            lastRunAt = prefs.getLong(KEY_LAST_RUN_AT, 0L).takeIf { it > 0 },
            lastResult = prefs.getString(KEY_LAST_RESULT, null)?.takeIf { it.isNotBlank() },
            error = prefs.getString(KEY_ERROR, null)?.takeIf { it.isNotBlank() },
        )
    }
}

class PoolRefreshJobService : JobService() {
    private var scope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters): Boolean {
        scope?.cancel()
        val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = jobScope
        jobScope.launch {
            var retry = false
            var result = "完成"
            var updateNotified = false
            coroutineScope {
                // 快照刷新与更新检查并行：慢节点或验签失败不再拖住更新通知
                val refresh = async { refreshSafely(applicationContext) }
                val update = async {
                    try {
                        AppUpdateCenter.checkInBackground(applicationContext)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("MirrorHubJob", "update check failed", e)
                        false
                    }
                }
                val (refreshResult, shouldRetry) = refresh.await()
                result = refreshResult
                retry = shouldRetry
                updateNotified = update.await()
            }
            if (updateNotified) result = "$result；已通知新版本"
            val next = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(PoolRefreshScheduler.INTERVAL_HOURS)
            PoolRefreshScheduler.recordRun(applicationContext, result, next)
            jobFinished(params, retry)
        }
        return true
    }

    private suspend fun refreshSafely(ctx: Context): Pair<String, Boolean> = try {
        refreshIfStale(ctx) to false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("MirrorHubJob", "refresh job failed", e)
        "失败：${e.javaClass.simpleName}: ${e.message.orEmpty()}".trim() to true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope?.cancel()
        scope = null
        return true
    }

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        super.onDestroy()
    }

    private suspend fun refreshIfStale(ctx: Context): String {
        val store = MirrorStore(ctx)
        val asset = runCatching {
            ctx.assets.open("mirrors.json").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        val cached = store.read()
        val cachedSig = store.readSignature()
        val verifiedCache = cached?.takeIf { PoolRefresh.verifySnapshot(it, cachedSig) }
        val current = PoolRefresh.pickSnapshot(verifiedCache, asset)
        if (!PoolRefresh.isStale(PoolRefresh.updatedAt(current), Instant.now())) return "已是最新，无需刷新"
        val bootstrap = runCatching {
            ctx.assets.open("bootstrap.json").bufferedReader().use { it.readText() }
        }.getOrNull()?.let { runCatching { BootstrapLoader.parse(it) }.getOrNull() }
        val outcome = SnapshotFetcher.fetch(bootstrap, current)
        if (outcome.got != null && outcome.gotSig != null) {
            store.write(outcome.got, outcome.gotSig)
            return "已更新节点快照（已验签）"
        }
        if (outcome.sawAny) return "节点返回的快照与本地一样，保持现状"
        if (outcome.rejected) throw IllegalStateException("节点清单验签失败或缺少签名，已拒绝更新")
        throw IllegalStateException("所有节点均未返回可用快照")
    }
}