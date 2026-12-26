package com.mirrorhub.android

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface ReadmeImageState {
    data object Loading : ReadmeImageState
    data class Loaded(val bitmap: androidx.compose.ui.graphics.ImageBitmap) : ReadmeImageState
    data object Failed : ReadmeImageState
}

/** README 单张图片：进入可视区才加载，失败可点重试；compact 用于徽章行内图。 */
@Composable
internal fun ReadmeAsyncImage(
    url: String,
    alt: String,
    nodes: List<NodeRow>,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val p = LocalLedger.current
    val context = LocalContext.current
    var attempt by remember(url) { mutableIntStateOf(0) }
    val mirrors = remember(url, nodes) { ReadmeImageLoader.mirrorUrls(url, nodes) }
    val state by produceState<ReadmeImageState>(
        initialValue = ReadmeImageState.Loading,
        key1 = url,
        key2 = attempt,
        key3 = mirrors,
    ) {
        value = ReadmeImageState.Loading
        val loaded = runCatching {
            ReadmeImageLoader.load(context, url, mirrors, if (compact) 720 else 1080)
        }.getOrNull()
        value = if (loaded != null) ReadmeImageState.Loaded(loaded) else ReadmeImageState.Failed
    }

    when (val current = state) {
        ReadmeImageState.Loading -> {
            if (compact) {
                Box(modifier.height(20.dp).width(88.dp).background(p.line2))
            } else {
                Box(
                    modifier.fillMaxWidth().height(128.dp).background(p.bg2).border(1.dp, p.line2),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("正在加载图片…", color = p.muted, fontSize = 10.sp)
                }
            }
        }
        is ReadmeImageState.Loaded -> {
            val bitmap = current.bitmap
            if (compact) {
                val aspect = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.2f, 12f)
                val width = (20f * aspect).coerceAtMost(240f).dp
                Image(
                    bitmap = bitmap,
                    contentDescription = alt.ifBlank { null },
                    modifier = modifier.height(20.dp).width(width).clickable(onClick = onOpen),
                    contentScale = ContentScale.Fit,
                )
            } else {
                BoxWithConstraints(modifier.fillMaxWidth()) {
                    val aspect = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 16f)
                    val height = (maxWidth.value / aspect).coerceIn(48f, 420f).dp
                    Image(
                        bitmap = bitmap,
                        contentDescription = alt.ifBlank { null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(height)
                            .border(1.dp, p.line2)
                            .clickable(onClick = onOpen),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
        ReadmeImageState.Failed -> {
            val retry: () -> Unit = { attempt++ }
            if (compact) {
                Box(
                    modifier.height(20.dp).width(88.dp).background(p.bg2).border(1.dp, p.line2).clickable(onClick = retry),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(alt.ifBlank { "图片" }, color = p.muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Column(
                    modifier.fillMaxWidth().background(p.bg2).border(1.dp, p.line2).clickable(onClick = retry).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        alt.ifBlank { "图片加载失败" },
                        color = p.text,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text("点此重试", color = p.blue, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}