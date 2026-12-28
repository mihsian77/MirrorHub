package com.mirrorhub.android

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 首页商店入口：已安装/可更新、我的 GitHub 星标、本地合集与收藏、最近更新、主题。 */
internal fun LazyListScope.storeHomeSections(state: UiState, vm: MainViewModel, startIndex: Int) {
    item {
        Spacer(Modifier.height(10.dp))
        LedgerSectionLabel(
            index = "%02d".format(startIndex),
            title = "已安装与可更新",
            action = if (state.apps.isNotEmpty()) "应用页 →" else null,
            onAction = if (state.apps.isNotEmpty()) ({ vm.selectTab(TAB_APPS) }) else null,
        )
    }
    item { StoreInstalledCard(state, vm) }

    item {
        Spacer(Modifier.height(10.dp))
        LedgerSectionLabel(
            index = "%02d".format(startIndex + 1),
            title = "我的 GitHub 星标",
            caption = if (!state.tokenSaved) "登录后同步" else if (state.starredTruncated) "${state.starred.size}+ 个公开仓库" else "${state.starred.size} 个公开仓库",
        )
    }
    item { StoreStarsCard(state, vm) }

    item {
        Spacer(Modifier.height(10.dp))
        LedgerSectionLabel(index = "%02d".format(startIndex + 2), title = "本地合集与收藏")
    }
    item { StoreLocalRow(state, vm) }

    item {
        Spacer(Modifier.height(10.dp))
        LedgerSectionLabel(index = "%02d".format(startIndex + 3), title = "最近更新")
    }
    item { StoreRecentUpdatesCard(state, vm) }

    item {
        Spacer(Modifier.height(10.dp))
        LedgerSectionLabel(
            index = "%02d".format(startIndex + 4),
            title = "主题",
            caption = "按 GitHub 搜索条件",
        )
    }
    items(StoreCatalog.themes) { theme -> StoreThemeCard(theme, vm) }
}

@Composable
private fun StoreInstalledCard(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val installed = state.apps.count { it.installed == true }
    val updatable = state.apps.mapNotNull { entry ->
        val update = state.appUpdates[entry.packageName]
        if (update?.hasUpdate == true) entry to update else null
    }
    LedgerCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                installed.toString(),
                color = p.text,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 36.sp,
            )
            Text(
                " 个已安装",
                modifier = Modifier.padding(bottom = 4.dp),
                color = p.muted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.weight(1f))
            if (updatable.isNotEmpty()) {
                SquareTag("${updatable.size} 个可更新", p.blue)
            } else if (!state.appsChecking && state.apps.isNotEmpty()) {
                SquareTag("没有可更新", p.muted)
            }
        }
        Text(
            buildString {
                append("上次检查 ")
                append(state.appsLastCheckedAt?.let { fmtTime(it) } ?: "未检查")
                append(" · 只检查关联 GitHub 仓库的已安装应用")
            },
            color = p.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        when {
            state.apps.isEmpty() -> Text(
                "还没有登记应用。去应用页扫描本机桌面应用，或在仓库页识别 APK 后登记。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            updatable.isEmpty() -> Text(
                if (state.appsChecking) "正在检查关联仓库的已安装应用…" else "没有发现可更新版本；扫描或登记应用后再检查。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            else -> {
                updatable.take(2).forEach { (entry, update) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            entry.label.ifBlank { entry.packageName },
                            modifier = Modifier.weight(1f),
                            color = p.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(8.dp))
                        SquareTag(update.candidate?.tag ?: "新版本", p.blue)
                    }
                }
                if (updatable.size > 2) {
                    Text(
                        "还有 ${updatable.size - 2} 个可更新，去应用页查看",
                        color = p.muted,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LedgerButton(
                text = if (state.appsChecking) "检查中…" else "检查更新",
                onClick = { vm.checkAppUpdates() },
                enabled = !state.appsChecking && state.apps.isNotEmpty(),
                height = 40.dp,
                modifier = Modifier.weight(1f),
            )
            LedgerOutlineButton(
                text = "打开应用页",
                onClick = { vm.selectTab(TAB_APPS) },
                height = 40.dp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StoreStarsCard(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    LedgerCard {
        if (!state.tokenSaved) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GitHub 未登录", modifier = Modifier.weight(1f), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                SquareTag("未登录", p.muted)
            }
            Text(
                "使用原生 GitHub 登录后同步你的公开星标；不需要手动填 token。不登录也能正常浏览和下载。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LedgerButton(
                    text = "GitHub 登录",
                    onClick = vm::openLogin,
                    height = 40.dp,
                    modifier = Modifier.weight(1f),
                )
                LedgerOutlineButton(
                    text = "手动 token",
                    onClick = { vm.selectTab(TAB_FAVORITES) },
                    height = 40.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        state.githubLogin?.let { "@$it" } ?: "已连接 GitHub",
                        color = p.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (state.githubAuthMode == "oauth") "原生 GitHub 登录 · 星标请求只直连 api.github.com" else "手动 token · 星标只直连 api.github.com",
                        color = p.muted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SquareTag(if (state.githubAuthMode == "oauth") "原生登录" else "token", p.green)
            }
            when {
                state.starredLoading && state.starred.isEmpty() -> Text("正在同步星标…", color = p.muted, fontSize = 11.sp)
                state.starredError != null && state.starred.isEmpty() -> Text(state.starredError, color = p.red, fontSize = 11.sp, lineHeight = 16.sp)
                !state.starredLoaded -> Text(
                    "尚未同步星标，点「刷新星标」拉取公开星标。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                state.starred.isEmpty() -> Text(
                    "还没有公开星标。进仓库页点「☆ 星标」后会同步到这里。",
                    color = p.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                else -> state.starred.take(3).forEachIndexed { index, repo ->
                    if (index > 0) LedgerDivider()
                    StoreUpdateRow(
                        title = repo.fullName.ifBlank { "未知仓库" },
                        detail = repo.description?.takeIf { it.isNotBlank() } ?: "GitHub 星标",
                        tag = "星标",
                        tagColor = p.blue,
                        onClick = { vm.openRepo(repo.fullName) },
                    )
                }
            }
            if (state.starredError != null && state.starred.isNotEmpty()) {
                Text(state.starredError, color = p.red, fontSize = 10.sp, lineHeight = 14.sp)
            }
            if (state.starred.size > 3) {
                Text(
                    "还有 ${state.starred.size - 3} 个公开星标，去收藏页查看全部。",
                    color = p.muted,
                    fontSize = 10.sp,
                )
            }
            if (state.starredTruncated) {
                Text(
                    "当前只加载了前 ${state.starred.size} 个公开星标，更多请到 GitHub 查看。",
                    color = p.muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LedgerOutlineButton(
                    text = if (state.starredLoading) "同步中…" else "刷新星标",
                    onClick = vm::refreshStars,
                    enabled = !state.starredLoading,
                    height = 40.dp,
                    modifier = Modifier.weight(1f),
                )
                LedgerOutlineButton(
                    text = "查看全部",
                    onClick = { vm.selectTab(TAB_FAVORITES) },
                    height = 40.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StoreLocalRow(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val favoriteUpdates = state.favorites.count { it.updates.isNotEmpty() }
    val collectionRepos = state.collections.sumOf { it.apps.size }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LedgerCard(modifier = Modifier.weight(1f), onClick = vm::openCollections) {
            Text("本地合集", color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    state.collections.size.toString(),
                    color = p.text,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 30.sp,
                )
                Text(" 个", modifier = Modifier.padding(bottom = 3.dp), color = p.muted, fontSize = 10.sp)
            }
            Text(
                if (state.collections.isEmpty()) "按场景分组 · 可导入导出 JSON" else "共 $collectionRepos 个仓库 · 仅存本机",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                minLines = 2,
            )
            Text("管理 / 新建 →", color = p.blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        LedgerCard(modifier = Modifier.weight(1f), onClick = { vm.selectTab(TAB_FAVORITES) }) {
            Text("本地收藏", color = p.muted, fontFamily = LedgerMono, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    state.favorites.size.toString(),
                    color = p.text,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 30.sp,
                )
                Text(" 个", modifier = Modifier.padding(bottom = 3.dp), color = p.muted, fontSize = 10.sp)
            }
            Text(
                if (favoriteUpdates > 0) "$favoriteUpdates 个有新动态 · 仓库/作者收藏" else "仓库与作者更新关注 · 不登录也能用",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                minLines = 2,
            )
            Text("查看收藏 →", color = p.blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "合集与收藏只保存在本机，不会上传。",
        color = p.muted,
        fontSize = 10.sp,
        lineHeight = 14.sp,
    )
}

@Composable
private fun StoreRecentUpdatesCard(state: UiState, vm: MainViewModel) {
    val p = LocalLedger.current
    val appRows = state.apps.mapNotNull { entry ->
        val update = state.appUpdates[entry.packageName]
        if (update?.hasUpdate == true) entry to update else null
    }
    val favRows = state.favorites.filter { it.updates.isNotEmpty() }
    LedgerCard {
        if (appRows.isEmpty() && favRows.isEmpty()) {
            Text(
                "暂无缓存的更新。刷新本地收藏或检查已安装应用后，新版本会列在这里。",
                color = p.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        } else {
            appRows.take(2).forEachIndexed { index, (entry, update) ->
                if (index > 0) LedgerDivider()
                StoreUpdateRow(
                    title = entry.label.ifBlank { entry.packageName },
                    detail = "可更新至 ${update.candidate?.tag ?: "新版本"}",
                    tag = "应用",
                    tagColor = p.blue,
                    onClick = { vm.selectTab(TAB_APPS) },
                )
            }
            favRows.take(2).forEachIndexed { index, fav ->
                if (appRows.isNotEmpty() || index > 0) LedgerDivider()
                StoreUpdateRow(
                    title = fav.name,
                    detail = fav.updates.joinToString(" · "),
                    tag = if (fav.isAuthor) "作者" else "仓库",
                    tagColor = p.amber,
                    onClick = { if (fav.isAuthor) vm.openAuthor(fav.name) else vm.openRepo(fav.name) },
                )
            }
            if (appRows.size + favRows.size > 4) {
                LedgerDivider()
                Text(
                    "还有 ${appRows.size + favRows.size - 4} 条更新，分别去应用页和收藏页查看。",
                    color = p.muted,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun StoreUpdateRow(
    title: String,
    detail: String,
    tag: String,
    tagColor: Color,
    onClick: () -> Unit,
) {
    val p = LocalLedger.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = p.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail,
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        SquareTag(tag, tagColor)
        Spacer(Modifier.width(4.dp))
        Text("→", color = p.muted, fontSize = 12.sp)
    }
}

@Composable
private fun StoreThemeCard(theme: StoreTheme, vm: MainViewModel) {
    val p = LocalLedger.current
    LedgerCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(theme.title, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    theme.caption,
                    color = p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                )
            }
            LedgerLink("更多 →", onClick = { vm.searchTheme(theme.id) })
        }
        Text(
            "GitHub 搜索：${theme.query}",
            color = p.muted,
            fontFamily = LedgerMono,
            fontSize = 9.sp,
            lineHeight = 13.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            theme.seeds.forEach { seed ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, p.line2)
                        .clickable { vm.openRepo(seed.repo) }
                        .padding(horizontal = 5.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            seed.name,
                            color = p.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            seed.repo,
                            color = p.muted,
                            fontFamily = LedgerMono,
                            fontSize = 8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}