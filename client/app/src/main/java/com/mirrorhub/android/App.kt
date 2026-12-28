package com.mirrorhub.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


@Composable
fun MirrorHubApp(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.msgSeq) {
        val msg = state.error ?: state.lastMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
    }

    val dark = isSystemInDarkTheme()
    val clipboard = LocalClipboardManager.current
    MirrorHubTheme(dark) {
        val p = LocalLedger.current
        val repo = state.repoView
        val author = state.authorView
        when {
            state.loginOpen -> GithubLoginScreen(state, vm, snackbar)
            state.settingsOpen -> SettingsScreen(state, vm, snackbar)
            state.authorOnTop && author != null -> AuthorScreen(author, state, vm, snackbar)
            repo != null -> RepoScreen(repo, state, vm, snackbar)
            state.collectionsOpen -> CollectionsScreen(state, vm, snackbar)
            author != null -> AuthorScreen(author, state, vm, snackbar)
            else -> Scaffold(
                topBar = { LedgerMasthead() },
                bottomBar = { LedgerIndexNav(state.tab, vm::selectTab) },
                snackbarHost = { LedgerSnackbarHost(snackbar) },
                containerColor = p.bg,
            ) { padding ->
                val content = Modifier.fillMaxSize().padding(padding).imePadding()
                when (state.tab) {
                    TAB_HOME -> HomeScreen(state, vm, content)
                    TAB_APPS -> AppsScreen(state, vm, content)
                    TAB_DOWNLOADS -> DownloadsScreen(state, vm, content)
                    TAB_FAVORITES -> FavoritesScreen(state, vm, content)
                    else -> NodesScreen(state, vm, content)
                }
            }
        }
        state.apkInspect?.let { inspect ->
            ApkInspectDialog(
                inspect = inspect,
                onCopy = { text ->
                    clipboard.setText(AnnotatedString(text))
                    vm.message("安装包信息已复制")
                },
                onClose = vm::closeApkInspect,
            )
        }
    }
}
