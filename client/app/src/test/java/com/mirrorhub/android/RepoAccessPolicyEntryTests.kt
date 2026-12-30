package com.mirrorhub.android

import android.app.Application
import android.content.Context
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepoAccessPolicyEntryTests {
    private lateinit var app: Application
    private lateinit var downloadDir: File

    private val blockedUrl = "https://github.com/mihsian77/PrivateTool/releases/download/v1/blocked.apk"
    private val blockedRaw = "https://github.com/mihsian77/PrivateTool/raw/main/secret.bin"
    private val allowedUrl = "https://github.com/mihsian77/MirrorHub/releases/download/v0.5.0-pre/mirrorhub-0.5.0-pre.apk"

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        downloadDir = File(app.getExternalFilesDir(null), "downloads").apply { mkdirs() }
        downloadDir.listFiles()?.forEach { it.delete() }
    }

    private fun queueJson(vararg tasks: JSONObject): String = JSONArray().apply {
        tasks.forEach { put(it) }
    }.toString()

    private fun taskJson(
        id: Long,
        url: String,
        status: String,
        target: File? = null,
    ): JSONObject = JSONObject().apply {
        put("id", id)
        put("url", url)
        put("status", status)
        put("title", "task-$id")
        put("targetPath", target?.absolutePath ?: "")
    }

    private fun partOf(name: String): Pair<File, File> {
        val target = File(downloadDir, name)
        val part = DownloadFiles.partFile(target)
        part.writeBytes(byteArrayOf(1, 2, 3))
        return target to part
    }

    private fun putQueue(json: String) {
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DOWNLOAD_QUEUE, json).commit()
    }

    @Test
    fun loadDownloadQueueDropsBlockedTasksAndKeepsAllowed() {
        val blockedParts = mutableListOf<File>()
        val queue = JSONArray()
        listOf("queued", "running", "paused").forEachIndexed { index, status ->
            val (target, part) = partOf("blocked-$status.apk")
            blockedParts += part
            queue.put(taskJson(index + 1L, if (index == 1) blockedRaw else blockedUrl, status, target))
        }
        val allowedTarget = File(downloadDir, "allowed.apk")
        queue.put(taskJson(10L, allowedUrl, "paused", allowedTarget))
        putQueue(queue.toString())

        val vm = MainViewModel(app)

        assertEquals(listOf(10L), vm.state.value.downloadQueue.map { it.id })
        blockedParts.forEach { assertFalse(it.exists()) }
        val persisted = JSONArray(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DOWNLOAD_QUEUE, "[]"))
        assertEquals(1, persisted.length())
        assertEquals(allowedUrl, persisted.getJSONObject(0).getString("url"))
    }

    @Test
    fun resumeTaskDropsBlockedPausedTaskWithoutQueueing() {
        val vm = MainViewModel(app)
        val (target, part) = partOf("resume-blocked.apk")
        vm._state.update {
            it.copy(
                downloadQueue = listOf(
                    DownloadTask(
                        id = 21L,
                        url = blockedUrl,
                        title = "blocked",
                        status = "paused",
                        targetPath = target.absolutePath,
                    ),
                ),
            )
        }

        vm.resumeTask(21L)

        assertTrue(vm.state.value.downloadQueue.isEmpty())
        assertEquals(RepoAccessPolicy.BLOCKED_MESSAGE, vm.state.value.error)
        assertFalse(part.exists())
        assertFalse(vm.state.value.downloading)
    }

    @Test
    fun runTaskDropsBlockedTaskBeforeStartingDownload() {
        val vm = MainViewModel(app)
        val (target, part) = partOf("run-blocked.apk")
        val task = DownloadTask(
            id = 31L,
            url = blockedUrl,
            title = "blocked",
            status = "queued",
            targetPath = target.absolutePath,
        )
        vm._state.update { it.copy(downloadQueue = listOf(task)) }

        vm.runTask(task)

        assertTrue(vm.state.value.downloadQueue.isEmpty())
        assertEquals(RepoAccessPolicy.BLOCKED_MESSAGE, vm.state.value.error)
        assertFalse(part.exists())
        assertNull(vm.state.value.activeTaskId)
    }

    @Test
    fun retrySingleBlockedHistoryDoesNotQueue() {
        val vm = MainViewModel(app)
        val row = HistoryRow(
            title = "blocked",
            url = blockedUrl,
            file = "",
            bytes = 0,
            nodeId = null,
            at = 0,
            ok = false,
            error = "failed",
        )

        vm.retryDownload(row)

        assertTrue(vm.state.value.downloadQueue.isEmpty())
        assertEquals(RepoAccessPolicy.BLOCKED_MESSAGE, vm.state.value.error)
    }

    @Test
    fun retryAllFailedSkipsBlockedHistory() {
        val vm = MainViewModel(app)
        val rows = listOf(
            HistoryRow("blocked-1", blockedUrl, "", 0, null, 0, ok = false),
            HistoryRow("blocked-2", blockedRaw, "", 0, null, 0, ok = false),
        )
        vm._state.update { it.copy(history = rows) }

        vm.retryAllFailed()

        assertTrue(vm.state.value.downloadQueue.isEmpty())
        assertEquals("有 2 条失败记录属于未开放仓库，未加入队列", vm.state.value.error)
        assertEquals(rows, vm.state.value.history)
    }

    @Test
    fun handleSharedTextBlocksWithoutOpeningRepoOrQueueing() {
        val vm = MainViewModel(app)

        vm.handleSharedText("看看这个 https://github.com/mihsian77/PrivateTool/releases/latest")

        assertTrue(vm.state.value.downloadQueue.isEmpty())
        assertEquals(RepoAccessPolicy.BLOCKED_MESSAGE, vm.state.value.error)
        assertNull(vm.state.value.repoView)
        assertNull(vm.state.value.authorView)
        assertEquals(TAB_HOME, vm.state.value.tab)
        assertFalse(vm.state.value.searchActive)
    }

    @Test
    fun checkRepoRejectsBlockedFavoriteWithoutRequest() {
        val vm = MainViewModel(app)
        val favorite = Favorite(
            key = "repo:mihsian77/PrivateTool",
            type = "repo",
            name = "mihsian77/PrivateTool",
            baselineAt = 0,
            knownTag = null,
            updates = emptyList(),
            checkedAt = 0,
            error = null,
        )

        val checked = vm.checkRepo(favorite, 123L)

        assertEquals(RepoAccessPolicy.BLOCKED_MESSAGE, checked.error)
        assertEquals(123L, checked.checkedAt)
        assertTrue(checked.updates.isEmpty())
    }

    @Test
    fun downloadAppUpdateRejectsBlockedRepoWithoutQueueing() {
        val vm = MainViewModel(app)
        val entry = InstalledAppEntry(
            packageName = "com.example.blocked",
            label = "Blocked",
            repoFullName = "mihsian77/PrivateTool",
            installed = true,
        )
        vm._state.update { it.copy(apps = listOf(entry)) }

        vm.downloadAppUpdate("com.example.blocked")

        assertTrue(vm.state.value.downloadQueue.isEmpty())
        assertEquals(RepoAccessPolicy.BLOCKED_MESSAGE, vm.state.value.error)
    }
}
