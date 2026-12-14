package io.github.mihsian77.mirrorhub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsState()
            // 仓库页/作者页是叠在标签页上的，返回键先退这一层，别直接退应用
            BackHandler(enabled = state.repoView != null || state.authorView != null) {
                if (state.repoView != null) vm.closeRepo() else vm.closeAuthor()
            }
            MirrorHubApp(vm = vm)
        }
    }
}
