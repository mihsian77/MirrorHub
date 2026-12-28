package com.mirrorhub.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.viewModels
import java.io.File

class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PoolRefreshScheduler.schedule(applicationContext)
        setContent {
            val vm: MainViewModel = mainViewModel
            val state by vm.state.collectAsState()

            // 系统目录选择器：挑一个目录当导出目标
            val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                val uri: Uri? = result.data?.data
                if (result.resultCode == RESULT_OK && uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                    }
                    vm.setExportTree(uri)
                }
            }

            // 单个文件的「另存为」
            val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                val uri: Uri? = result.data?.data
                val path = vm.state.value.saveAsPath
                if (result.resultCode == RESULT_OK && uri != null && path != null) {
                    vm.exportFileTo(path, uri)
                }
            }

            // Android 13+ 下载进度与更新通知需要通知权限；拒绝也不影响下载本身
            var notifyAsked by rememberSaveable { mutableStateOf(false) }
            val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) vm.onUpdateNotificationPermissionGranted()
            }
            LaunchedEffect(state.downloading || state.updateAvailable) {
                if ((state.downloading || state.updateAvailable) && !notifyAsked &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifyAsked = true
                    runCatching { notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
            }

            LaunchedEffect(state.pickDirSeq) {
                if (state.pickDirSeq > 0) treePicker.launch(ExportDir.intentForTree())
            }
            LaunchedEffect(state.saveAsSeq) {
                val path = state.saveAsPath
                if (state.saveAsSeq > 0 && path != null) {
                    val f = File(path)
                    saveAs.launch(ExportDir.intentForSave(FileOpener.mimeOf(f), f.name))
                }
            }

            // 设置页、仓库页、作者页、合集页叠在标签页上，返回键先退最上面一层，别直接退应用
            BackHandler(enabled = state.loginOpen || state.settingsOpen || state.collectionsOpen || state.repoView != null || state.authorView != null) {
                when {
                    state.loginOpen -> vm.closeLogin()
                    state.settingsOpen -> vm.closeSettings()
                    state.authorOnTop && state.authorView != null -> vm.closeAuthor()
                    state.repoView != null -> vm.closeRepo()
                    state.collectionsOpen -> vm.closeCollections()
                    else -> vm.closeAuthor()
                }
            }
            MirrorHubApp(vm = vm)
        }
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        mainViewModel.onHostResume()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val data = intent.dataString
            if (GitHubOAuth.isCallbackUri(data)) {
                // 清掉回调数据，屏幕旋转/字体变化重建 Activity 时不会重复兑换授权码
                intent.data = null
                mainViewModel.handleGithubCallback(data)
                return
            }
        }
        if (intent?.action == AppUpdateCenter.ACTION_UPDATE) {
            val download = intent.getBooleanExtra(AppUpdateCenter.EXTRA_DOWNLOAD, false)
            // 清掉 action 与 extra，屏幕旋转/字体变化重建 Activity 时不会再次触发下载
            intent.action = null
            intent.removeExtra(AppUpdateCenter.EXTRA_DOWNLOAD)
            if (download) mainViewModel.onUpdateNotificationDownload() else mainViewModel.openSettingsAbout()
            return
        }
        handleShareIntent(intent)
    }

    /** 系统分享文本/链接进 MirrorHub：只处理 text/plain，处理一次后清掉 EXTRA_TEXT 防重建重复触发。 */
    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("text/plain") != true) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        if (text.isBlank()) return
        intent.removeExtra(Intent.EXTRA_TEXT)
        mainViewModel.handleSharedText(text)
    }
}
