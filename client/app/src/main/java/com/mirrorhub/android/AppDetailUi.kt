package com.mirrorhub.android

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** 应用图标占位：账本风方形印章，取应用名或仓库名首字。 */
@Composable
internal fun AppGlyph(name: String, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    val clean = name.trim().trimStart('@')
    val letter = clean.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier
            .size(size)
            .background(p.bg2)
            .border(1.dp, p.frame),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letter,
            color = p.blue,
            fontSize = (size.value * 0.42f).coerceIn(16f, 30f).sp,
            fontWeight = FontWeight.Black,
        )
    }
}

/** 仓库最新一个带 APK 的 Release 资产；没有 APK 的仓库返回 null。 */
internal fun latestApkAsset(repo: RepoView): Pair<GitHubApi.VersionEntry, GitHubApi.ReleaseAsset>? {
    val releases = repo.versions.filter { it.fromRelease }
    val ordered = releases.filter { !it.prerelease } + releases.filter { it.prerelease }
    return ordered.firstNotNullOfOrNull { version ->
        version.assets.firstOrNull { it.name.lowercase().endsWith(".apk") }?.let { version to it }
    }
}

/** 在已下载文件里找属于这个仓库的 APK，供仓库页直接发起本地检查。 */
internal fun localApkForRepo(state: UiState, fullName: String): String? {
    val parts = fullName.split('/', limit = 2)
    if (parts.size < 2) return null
    val owner = parts[0]
    val repo = parts[1]
    val historyByPath = state.history.filter { it.ok }.associateBy { it.file }
    return state.files.firstOrNull { row ->
        if (!row.name.lowercase().endsWith(".apk")) return@firstOrNull false
        val url = historyByPath[row.path]?.url ?: return@firstOrNull false
        val parsed = GitHubUrl.parse(url)
        parsed.kind == GitHubUrl.Kind.RELEASE &&
            parsed.owner.equals(owner, ignoreCase = true) &&
            parsed.repo.equals(repo, ignoreCase = true)
    }?.path
}

/**
 * 仓库页的应用详情卡片：有 APK 资产或已检查过的安装包时显示。
 * 下载前展示最新 APK 资产的基本信息；检查过本地 APK 后回填包名、版本、SDK、权限数与签名指纹。
 */
@Composable
internal fun RepoAppDetail(
    repo: RepoView,
    info: GitHubApi.RepoInfo,
    state: UiState,
    onInspect: (String) -> Unit,
    onRegister: (ApkInfo) -> Unit,
) {
    val p = LocalLedger.current
    val cached = state.apkCache[repo.fullName]
    val latest = latestApkAsset(repo)
    if (cached == null && latest == null) return
    val fallbackName = repo.fullName.substringAfter('/')
    val displayName = cached?.label?.takeIf { it.isNotBlank() } ?: fallbackName
    val localPath = localApkForRepo(state, repo.fullName)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .border(1.dp, p.frame)
            .background(p.panel)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppGlyph(displayName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayName,
                        modifier = Modifier.weight(1f),
                        color = p.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (cached != null) SquareTag("已识别", p.blue)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    cached?.packageName ?: "下载 APK 后读取包名、SDK、权限与签名",
                    color = if (cached != null) p.text else p.muted,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                cached?.let { apk ->
                    Spacer(Modifier.height(3.dp))
                    Text(
                        buildString {
                            append(apk.versionName ?: "—")
                            append(" · code ").append(apk.versionCode ?: "—")
                            apk.minSdk?.let { append(" · 最低 API ").append(it) }
                        },
                        color = p.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (latest != null) {
            Spacer(Modifier.height(9.dp))
            LedgerDivider(color = p.line2)
            Spacer(Modifier.height(7.dp))
            val (version, asset) = latest
            val abi = AssetGroup.abiOf(asset.name)
            Text(
                "最新安装包 · ${version.tag}",
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                asset.name,
                color = p.text,
                fontFamily = LedgerMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(fmtBytes(asset.size))
                    if (abi != null) append(" · ").append(abi)
                    if (asset.digest?.startsWith("sha256:", ignoreCase = true) == true) append(" · 带 SHA-256 摘要")
                },
                color = p.muted,
                fontSize = 10.sp,
            )
        }

        cached?.let { apk ->
            Spacer(Modifier.height(8.dp))
            LedgerDivider(color = p.line2)
            Spacer(Modifier.height(7.dp))
            Text("签名证书 SHA-256", color = p.muted, fontSize = 9.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                apk.signerSha256 ?: "未读取到",
                color = p.text,
                fontFamily = LedgerMono,
                fontSize = 9.sp,
                lineHeight = 13.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append("签名 ").append(apk.signatureSchemes.joinToString(" / ").ifBlank { "未识别" })
                    append(" · ").append(apk.permissions.size).append(" 项权限")
                    if (apk.nativeAbis.isNotEmpty()) append(" · ").append(apk.nativeAbis.joinToString(" / "))
                },
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }

        Spacer(Modifier.height(8.dp))
        if (localPath != null) {
            LedgerLink("检查已下载的安装包", onClick = { onInspect(localPath) })
        } else if (cached == null) {
            Text(
                "下载后在文件页点「检查安装包」，这里会回填真实包名、权限和签名。",
                color = p.muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
        }
        cached?.let { apk ->
            val registered = state.apps.any { it.packageName == apk.packageName }
            if (registered) {
                Text("已登记到应用管理，可在「应用」页检查更新", color = p.green, fontSize = 10.sp, lineHeight = 15.sp)
            } else {
                LedgerLink("登记到应用管理", onClick = { onRegister(apk) })
            }
        }
    }
}

/** 文件页的安装包信息弹窗：展示 AndroidManifest 与签名解析结果，可复制纯文本摘要。 */
@Composable
internal fun ApkInspectDialog(
    inspect: ApkInspectUi,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        ApkInspectPanel(inspect, onCopy, onClose)
    }
}

/** 弹窗内容面板单独抽出，Android 上用 Dialog 承载，桌面预览直接叠在同一张画面上。 */
@Composable
internal fun ApkInspectPanel(
    inspect: ApkInspectUi,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
) {
    val p = LocalLedger.current
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, p.frame)
            .background(p.panel)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "安装包信息",
                modifier = Modifier.weight(1f),
                color = p.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                inspect.fileName,
                color = p.muted,
                fontFamily = LedgerMono,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        LedgerDivider(color = p.line2)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when {
                inspect.loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = p.text, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在读取 AndroidManifest 与签名证书…", color = p.muted, fontSize = 11.sp)
                    }
                }
                inspect.info == null -> {
                    Text("读取失败：${inspect.error ?: "未知错误"}", color = p.red, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("文件可能已损坏、未下载完整，或不是标准 APK。", color = p.muted, fontSize = 10.sp, lineHeight = 15.sp)
                }
                else -> {
                    val info = inspect.info
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppGlyph(info.label?.takeIf { it.isNotBlank() } ?: info.packageName, size = 46.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                info.label?.takeIf { it.isNotBlank() } ?: "未内联应用名",
                                color = p.text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                info.packageName,
                                color = p.blue,
                                fontFamily = LedgerMono,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LedgerDivider(color = p.line2)
                    Spacer(Modifier.height(6.dp))
                    ApkField("版本", "${info.versionName ?: "—"} · versionCode ${info.versionCode ?: "—"}")
                    ApkField("SDK", "最低 API ${info.minSdk ?: "—"} / 目标 API ${info.targetSdk ?: "—"}")
                    ApkField("大小", fmtBytes(info.sizeBytes))
                    ApkField("原生 ABIs", info.nativeAbis.joinToString(" / ").ifBlank { "无" })
                    ApkField(
                        "签名",
                        "${info.signatureSchemes.joinToString(" / ").ifBlank { "未识别" }} · ${info.signerCount} 位签名者",
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("签名证书 SHA-256", color = p.muted, fontSize = 9.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        info.signerSha256 ?: "未读取到",
                        color = p.text,
                        fontFamily = LedgerMono,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("权限 ${info.permissions.size} 项", color = p.muted, fontSize = 9.sp)
                    Spacer(Modifier.height(2.dp))
                    if (info.permissions.isEmpty()) {
                        Text("未声明权限", color = p.muted, fontSize = 10.sp)
                    } else {
                        info.permissions.forEach { permission ->
                            Text(
                                "· $permission",
                                color = p.text,
                                fontFamily = LedgerMono,
                                fontSize = 9.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "只在本机读取这个 APK 本身，不联网、不上传；结果会缓存在应用私有设置里。",
                        color = p.muted,
                        fontSize = 9.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            inspect.info?.let { info ->
                LedgerLink("复制信息", onClick = { onCopy(ApkInspector.summary(info)) })
                Spacer(Modifier.width(16.dp))
            }
            LedgerLink("关闭", color = p.muted, onClick = onClose)
        }
    }
}

@Composable
private fun ApkField(label: String, value: String) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Text(value, color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp)
    }
}