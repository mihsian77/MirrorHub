package io.github.mihsian77.mirrorhub

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * 节点快照的后台定时刷新。
 *
 * 用系统 JobScheduler 而不是 WorkManager：本地离线缓存里只有 work-runtime 2.11.2，
 * 它要求 compileSdk 35 + AGP 8.6，当前工程是 compileSdk 34 + AGP 8.5.2，没必要为了一个周期任务抬 SDK。
 * JobInfo.setPersisted 需要 RECEIVE_BOOT_COMPLETED，重启后由系统恢复。
 */
object PoolRefreshScheduler {
    const val JOB_ID = 0x4d48
    val INTERVAL_HOURS: Long = PoolRefresh.TTL_HOURS.toLong()

    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (runCatching { scheduler.getPendingJob(JOB_ID) }.getOrNull() != null) return
        runCatching {
            val job = JobInfo.Builder(JOB_ID, ComponentName(app, PoolRefreshJobService::class.java))
                .setPeriodic(TimeUnit.HOURS.toMillis(INTERVAL_HOURS))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
            scheduler.schedule(job)
        }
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
            try {
                refreshIfStale(applicationContext)
            } catch (_: Exception) {
                retry = true
            } finally {
                jobFinished(params, retry)
            }
        }
        return true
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

    private suspend fun refreshIfStale(ctx: Context) {
        val store = MirrorStore(ctx)
        val asset = runCatching {
            ctx.assets.open("mirrors.json").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        val current = PoolRefresh.pickSnapshot(store.read(), asset)
        if (!PoolRefresh.isStale(PoolRefresh.updatedAt(current), Instant.now())) return
        val bootstrap = runCatching {
            ctx.assets.open("bootstrap.json").bufferedReader().use { it.readText() }
        }.getOrNull()?.let { runCatching { BootstrapLoader.parse(it) }.getOrNull() }
        val outcome = SnapshotFetcher.fetch(bootstrap, current)
        outcome.got?.let { store.write(it) }
    }
}