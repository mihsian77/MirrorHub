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


// ---------- 工具 ----------

internal fun kindLabel(kind: GitHubUrl.Kind): String = when (kind) {
    GitHubUrl.Kind.RELEASE -> "Release 产物"
    GitHubUrl.Kind.RELEASE_PAGE -> "Release 页面"
    GitHubUrl.Kind.ARCHIVE -> "源码包"
    GitHubUrl.Kind.RAW -> "raw 文件"
    GitHubUrl.Kind.BLOB -> "blob 文件"
    GitHubUrl.Kind.REPO -> "仓库地址"
    GitHubUrl.Kind.AUTHOR -> "用户/组织主页"
    GitHubUrl.Kind.DIRECT -> "HTTP(S) 直链"
    GitHubUrl.Kind.UNSUPPORTED -> "暂不支持的链接"
    GitHubUrl.Kind.UNKNOWN -> "未识别"
}

internal fun repoOfUrl(url: GitHubUrl?): String {
    if (url == null) return ""
    return if (url.repo.isBlank()) url.owner else "${url.owner}/${url.repo}"
}

internal fun languageColor(language: String): Color = when (language.lowercase()) {
    "kotlin" -> Color(0xFFA97BFF)
    "java" -> Color(0xFFB07219)
    "c" -> Color(0xFF555555)
    "c++" -> Color(0xFFF34B7D)
    "c#" -> Color(0xFF178600)
    "python" -> Color(0xFF3572A5)
    "javascript" -> Color(0xFFF1E05A)
    "typescript" -> Color(0xFF3178C6)
    "rust" -> Color(0xFFDEA584)
    "go" -> Color(0xFF00ADD8)
    "shell" -> Color(0xFF89E051)
    "html" -> Color(0xFFE34C26)
    "css" -> Color(0xFF563D7C)
    "swift" -> Color(0xFFF05138)
    "dart" -> Color(0xFF00B4AB)
    "lua" -> Color(0xFF000080)
    "php" -> Color(0xFF4F5D95)
    "ruby" -> Color(0xFF701516)
    else -> Color(0xFF8B949E)
}

internal fun fmtCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(Locale.US, n / 1_000_000.0)
    n >= 1000 -> "%.1fk".format(Locale.US, n / 1000.0)
    else -> n.toString()
}

internal fun fmtBytes(bytes: Long): String = Diagnostics.formatProgressBytes(bytes)

internal fun fmtTime(at: Long): String {
    val now = Date()
    val then = Date(at)
    val thisYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(now)
    val thatYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(then)
    val pattern = if (thisYear == thatYear) "MM-dd HH:mm" else "yyyy-MM-dd"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(then)
}

internal fun fmtSpeed(bytesPerSec: Long): String =
    if (bytesPerSec > 0) "${fmtBytes(bytesPerSec)}/s" else "—"

internal fun fmtDuration(seconds: Long): String {
    if (seconds < 60) return "${seconds.coerceAtLeast(1)} 秒"
    val minutes = seconds / 60
    val secs = seconds % 60
    return if (minutes < 60) "${minutes} 分 ${secs} 秒" else "${minutes / 60} 时 ${minutes % 60} 分"
}

internal fun capLabel(cap: String): String = when (cap) {
    "raw" -> "raw 原文件"
    "release" -> "release 发布资产"
    "clone" -> "clone git 克隆"
    "api" -> "api 接口"
    else -> cap
}
