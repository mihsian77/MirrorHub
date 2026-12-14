package io.github.mihsian77.mirrorhub

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = viewModel()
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

            // 仓库页/作者页是叠在标签页上的，返回键先退这一层，别直接退应用
            BackHandler(enabled = state.repoView != null || state.authorView != null) {
                if (state.repoView != null) vm.closeRepo() else vm.closeAuthor()
            }
            MirrorHubApp(vm = vm)
        }
    }
}
