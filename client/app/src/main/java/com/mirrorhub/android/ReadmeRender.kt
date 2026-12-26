package com.mirrorhub.android

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** README 渲染回调环境：链接与图片都先过 MarkdownUrls 校验，再用浏览器打开。 */
internal class ReadmeRenderEnv(
    val owner: String,
    val repo: String,
    val branch: String,
    val nodes: List<NodeRow>,
    val openLink: (String) -> Unit,
    val openImage: (String) -> Unit,
    val copy: (String) -> Unit,
)

/** README 标题、在线翻译入口；译文直接复用全局翻译缓存，不破坏 Markdown 原文渲染。 */
/** README 里链接、徽章和代码会把英文比例抬高；有足够中文正文时不主动展示翻译入口。 */
private fun shouldOfferReadmeTranslation(text: String): Boolean {
    if (!looksEnglish(text)) return false
    val visible = text
        .replace(Regex("(?s)```.*?```"), " ")
        .replace(Regex("(?s)~~~.*?~~~"), " ")
        .replace(Regex("https?://\\S+"), " ")
        .replace(Regex("<[^>]+>"), " ")
    var latin = 0
    var cjk = 0
    for (c in visible) {
        when {
            c in 'A'..'Z' || c in 'a'..'z' -> latin++
            c in '\u4e00'..'\u9fff' -> cjk++
        }
    }
    return cjk < 8 || latin > cjk * 3
}

@Composable
internal fun RepoReadmeHeader(
    readme: String,
    state: UiState,
    vm: MainViewModel,
) {
    val p = LocalLedger.current
    val clipboard = LocalClipboardManager.current
    val key = readme.trim()
    val translated = state.translations[key]
    var showTranslated by remember(key) { mutableStateOf(translated != null) }
    LaunchedEffect(translated) {
        if (translated != null) showTranslated = true
    }
    Column(Modifier.fillMaxWidth()) {
        LedgerSectionLabel(title = "README", caption = "原生渲染 · 来自默认分支")
        if (shouldOfferReadmeTranslation(key)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when {
                    key in state.translating -> Text("正在翻译…", color = p.muted, fontSize = 10.sp)
                    state.translateErrors[key] != null -> {
                        SmallTextLink("重试翻译", p.blue, 10) { vm.translate(key) }
                        SmallTextLink("用其他应用翻译", p.blue, 10) { vm.shareText(key) }
                    }
                    translated != null -> {
                        SmallTextLink(if (showTranslated) "看原文" else "看译文", p.blue, 10) {
                            showTranslated = !showTranslated
                        }
                        SmallTextLink("复制译文", p.blue, 10) {
                            clipboard.setText(AnnotatedString(translated))
                            vm.message("译文已复制")
                        }
                    }
                    else -> SmallTextLink("在线译成中文", p.blue, 10) { vm.translate(key) }
                }
                SmallTextLink("复制原文", p.muted, 10) {
                    clipboard.setText(AnnotatedString(key))
                    vm.message("README 原文已复制")
                }
            }
            state.translateErrors[key]?.let { error ->
                Text(error, color = p.red, fontSize = 10.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(4.dp))
            }
            if (showTranslated && translated != null) {
                LedgerCard(padding = 10.dp) {
                    Text(translated, color = p.text, fontSize = 11.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** README 单个顶层块：作为独立 LazyColumn item 渲染，图片随滚动进入可视区才加载。 */
@Composable
internal fun ReadmeBlockPanel(
    block: Markdown.Block,
    first: Boolean,
    last: Boolean,
    env: ReadmeRenderEnv,
) {
    val p = LocalLedger.current
    val topPad = if (first) 11.dp else 5.dp
    val bottomPad = if (last) 12.dp else 5.dp
    Column(
        Modifier
            .fillMaxWidth()
            .background(p.panel)
            .drawBehind {
                val stroke = 1.dp.toPx()
                val half = stroke / 2f
                drawLine(p.frame, Offset(half, 0f), Offset(half, size.height), stroke)
                drawLine(p.frame, Offset(size.width - half, 0f), Offset(size.width - half, size.height), stroke)
                if (first) drawLine(p.frame, Offset(0f, half), Offset(size.width, half), stroke)
                if (last) drawLine(p.frame, Offset(0f, size.height - half), Offset(size.width, size.height - half), stroke)
            }
            .padding(start = 13.dp, end = 13.dp, top = topPad, bottom = bottomPad),
    ) {
        ReadmeBlockContent(block, env)
    }
}

@Composable
private fun ReadmeBlockContent(
    block: Markdown.Block,
    env: ReadmeRenderEnv,
) {
    val p = LocalLedger.current
    when (block) {
        is Markdown.Block.Heading -> {
            val size = when (block.level) {
                1 -> 18
                2 -> 15
                3 -> 13
                4 -> 12
                else -> 11
            }
            val line = when (block.level) {
                1 -> 24
                2 -> 21
                else -> size + 5
            }
            val weight = when (block.level) {
                1 -> FontWeight.Black
                2 -> FontWeight.Bold
                else -> FontWeight.Bold
            }
            Column(Modifier.fillMaxWidth()) {
                ReadmeInlineText(
                    inlines = block.inlines,
                    env = env,
                    fontSize = size,
                    lineHeight = line,
                    fontWeight = weight,
                )
                if (block.level <= 2) {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line2))
                }
            }
        }

        is Markdown.Block.Paragraph -> ReadmeParagraph(block.inlines, env)

        is Markdown.Block.CodeBlock -> {
            Column(Modifier.fillMaxWidth().background(p.bg2).border(1.dp, p.line2)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 9.dp, end = 7.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        block.language?.takeIf { it.isNotBlank() }?.uppercase(Locale.US) ?: "CODE",
                        modifier = Modifier.weight(1f),
                        color = p.muted,
                        fontFamily = LedgerMono,
                        fontSize = 9.sp,
                    )
                    SmallTextLink("复制", p.blue, 9) { env.copy(block.code) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.line2))
                Text(
                    block.code,
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp),
                    color = p.text,
                    fontFamily = LedgerMono,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    softWrap = false,
                )
            }
        }

        is Markdown.Block.Quote -> {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(p.amber))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    block.blocks.forEach { child ->
                        Box(Modifier.fillMaxWidth()) {
                            ReadmeBlockContent(child, env)
                        }
                    }
                }
            }
        }

        is Markdown.Block.ListBlock -> ReadmeListBlock(block, env)

        is Markdown.Block.Table -> ReadmeTable(block, env)

        is Markdown.Block.Details -> ReadmeDetails(block, env)

        Markdown.Block.Rule -> {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line2))
        }
    }
}

@Composable
private fun ReadmeListBlock(block: Markdown.Block.ListBlock, env: ReadmeRenderEnv) {
    val p = LocalLedger.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        block.items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth()) {
                val marker = when {
                    block.ordered -> "${block.start + index}."
                    item.checked == true -> "☑"
                    item.checked == false -> "☐"
                    else -> "•"
                }
                Text(
                    marker,
                    modifier = Modifier.width(22.dp).padding(top = if (block.ordered) 1.dp else 0.dp),
                    color = if (item.checked == true) p.blue else p.muted,
                    fontFamily = if (block.ordered) LedgerMono else FontFamily.Default,
                    fontSize = if (block.ordered) 10.sp else 11.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (item.checked != null) FontWeight.Bold else FontWeight.Normal,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    item.blocks.forEach { child ->
                        Box(Modifier.fillMaxWidth()) { ReadmeBlockContent(child, env) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadmeTable(block: Markdown.Block.Table, env: ReadmeRenderEnv) {
    val p = LocalLedger.current
    val cols = maxOf(block.headers.size, block.rows.maxOfOrNull { it.size } ?: 0)
    if (cols == 0) return
    val cellWidth = when {
        cols <= 2 -> 142.dp
        cols == 3 -> 104.dp
        else -> 92.dp
    }
    Column(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .border(1.dp, p.line2),
    ) {
        Row {
            (0 until cols).forEach { c ->
                ReadmeTableCell(
                    inlines = block.headers.getOrNull(c).orEmpty(),
                    env = env,
                    width = cellWidth,
                    align = block.aligns.getOrNull(c) ?: Markdown.Align.LEFT,
                    header = true,
                )
            }
        }
        block.rows.forEach { row ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line2))
            Row {
                (0 until cols).forEach { c ->
                    ReadmeTableCell(
                        inlines = row.getOrNull(c).orEmpty(),
                        env = env,
                        width = cellWidth,
                        align = block.aligns.getOrNull(c) ?: Markdown.Align.LEFT,
                        header = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadmeTableCell(
    inlines: List<Markdown.Inline>,
    env: ReadmeRenderEnv,
    width: Dp,
    align: Markdown.Align,
    header: Boolean,
) {
    val p = LocalLedger.current
    val textAlign = when (align) {
        Markdown.Align.LEFT -> TextAlign.Start
        Markdown.Align.CENTER -> TextAlign.Center
        Markdown.Align.RIGHT -> TextAlign.End
    }
    Box(
        Modifier
            .width(width)
            .background(if (header) p.bg2 else Color.Transparent)
            .padding(horizontal = 7.dp, vertical = 6.dp),
    ) {
        ReadmeInlineText(
            inlines = inlines,
            env = env,
            fontSize = 10,
            lineHeight = 16,
            fontWeight = if (header) FontWeight.Bold else null,
            textAlign = textAlign,
        )
    }
}

@Composable
private fun ReadmeDetails(block: Markdown.Block.Details, env: ReadmeRenderEnv) {
    val p = LocalLedger.current
    var expanded by remember(block) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().border(1.dp, p.line2)) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (expanded) "▾" else "▸", color = p.blue, fontSize = 12.sp)
            Spacer(Modifier.width(5.dp))
            Box(Modifier.weight(1f)) {
                ReadmeInlineText(
                    inlines = block.summary,
                    env = env,
                    fontSize = 11,
                    lineHeight = 17,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (expanded) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line2))
            Column(
                Modifier.fillMaxWidth().padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                block.blocks.forEach { child ->
                    Box(Modifier.fillMaxWidth()) { ReadmeBlockContent(child, env) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadmeParagraph(inlines: List<Markdown.Inline>, env: ReadmeRenderEnv) {
    val chunks = remember(inlines, env.owner, env.repo, env.branch) {
        chunkInlines(inlines, env)
    }
    val hasImage = chunks.any { it.image != null }
    if (!hasImage) {
        ReadmeInlineText(inlines = inlines, env = env, fontSize = 11, lineHeight = 18)
        return
    }
    val meaningful = chunks.filter { chunk ->
        chunk.image != null || chunk.text?.any { inline ->
            inline !is Markdown.Inline.Break && !(inline is Markdown.Inline.Text && inline.text.isBlank())
        } == true
    }
    val standalone = meaningful.singleOrNull()?.takeIf { it.image != null }
    if (standalone != null) {
        ReadmeStandaloneImage(standalone.image!!, standalone.link, env)
        return
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (chunk in chunks) {
            val image = chunk.image
            if (image != null) {
                ReadmeInlineImage(image, chunk.link, env)
            } else if (chunk.text != null) {
                ReadmeInlineText(inlines = chunk.text, env = env, fontSize = 11, lineHeight = 18)
            }
        }
    }
}

@Composable
private fun ReadmeStandaloneImage(
    image: Markdown.Inline.Image,
    link: String?,
    env: ReadmeRenderEnv,
) {
    val p = LocalLedger.current
    val resolved = MarkdownUrls.resolveImage(image.url, env.owner, env.repo, env.branch)
    if (resolved == null) {
        Text(
            image.alt.ifBlank { "图片地址不安全，已拦截" },
            color = p.muted,
            fontSize = 10.sp,
            modifier = Modifier.fillMaxWidth().background(p.bg2).border(1.dp, p.line2).padding(10.dp),
        )
        return
    }
    ReadmeAsyncImage(
        url = resolved,
        alt = image.alt,
        nodes = env.nodes,
        compact = false,
        onOpen = { if (link != null) env.openLink(link) else env.openImage(image.url) },
    )
}

@Composable
private fun ReadmeInlineImage(
    image: Markdown.Inline.Image,
    link: String?,
    env: ReadmeRenderEnv,
) {
    val resolved = MarkdownUrls.resolveImage(image.url, env.owner, env.repo, env.branch) ?: return
    ReadmeAsyncImage(
        url = resolved,
        alt = image.alt,
        nodes = env.nodes,
        compact = true,
        onOpen = { if (link != null) env.openLink(link) else env.openImage(image.url) },
    )
}

private data class InlineChunk(
    val text: List<Markdown.Inline>? = null,
    val image: Markdown.Inline.Image? = null,
    val link: String? = null,
)

private fun chunkInlines(inlines: List<Markdown.Inline>, env: ReadmeRenderEnv): List<InlineChunk> {
    val out = mutableListOf<InlineChunk>()
    val textBuf = mutableListOf<Markdown.Inline>()
    fun flush() {
        if (textBuf.isNotEmpty()) {
            out.add(InlineChunk(text = textBuf.toList()))
            textBuf.clear()
        }
    }
    for (inline in inlines) {
        if (inline is Markdown.Inline.Image) {
            flush()
            out.add(InlineChunk(image = inline))
            continue
        }
        if (inline is Markdown.Inline.Link) {
            val resolved = MarkdownUrls.resolveLink(inline.url, env.owner, env.repo, env.branch)
            val images = inline.children.filterIsInstance<Markdown.Inline.Image>()
            val hasText = inline.children.any { child ->
                child !is Markdown.Inline.Image && child !is Markdown.Inline.Break &&
                    !(child is Markdown.Inline.Text && child.text.isBlank())
            }
            if (images.isNotEmpty() && !hasText) {
                flush()
                images.forEach { image -> out.add(InlineChunk(image = image, link = resolved)) }
                continue
            }
        }
        textBuf.add(inline)
    }
    flush()
    return out
}

@Composable
private fun ReadmeInlineText(
    inlines: List<Markdown.Inline>,
    env: ReadmeRenderEnv,
    fontSize: Int,
    lineHeight: Int,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
) {
    val p = LocalLedger.current
    val annotated = remember(inlines, p, fontSize, env.owner, env.repo, env.branch) {
        buildReadmeAnnotated(inlines, p, fontSize, env)
    }
    ClickableText(
        text = annotated,
        style = TextStyle(
            color = p.text,
            fontSize = fontSize.sp,
            lineHeight = lineHeight.sp,
            fontFamily = LedgerSans,
            fontWeight = fontWeight,
            textAlign = textAlign ?: TextAlign.Start,
        ),
        onClick = { offset ->
            annotated.getStringAnnotations("URL", offset, offset).firstOrNull()?.let { annotation ->
                env.openLink(annotation.item)
            }
        },
    )
}

private fun buildReadmeAnnotated(
    inlines: List<Markdown.Inline>,
    p: LedgerPalette,
    fontSize: Int,
    env: ReadmeRenderEnv,
): AnnotatedString = buildAnnotatedString {
    val b = this
    fun appendList(list: List<Markdown.Inline>) {
        for (inline in list) {
            when (inline) {
                is Markdown.Inline.Text -> b.append(inline.text)
                Markdown.Inline.Break -> b.append('\n')
                is Markdown.Inline.Code -> {
                    b.withStyle(
                        SpanStyle(
                            fontFamily = LedgerMono,
                            fontSize = (fontSize - 0.5f).sp,
                            background = p.bg2,
                            color = p.text,
                        ),
                    ) { b.append(inline.text) }
                }
                is Markdown.Inline.Emph -> b.withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) {
                    appendList(inline.children)
                }
                is Markdown.Inline.Strong -> b.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendList(inline.children)
                }
                is Markdown.Inline.Strike -> b.withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    appendList(inline.children)
                }
                is Markdown.Inline.Link -> {
                    val resolved = MarkdownUrls.resolveLink(inline.url, env.owner, env.repo, env.branch)
                    if (resolved != null) {
                        b.pushStringAnnotation("URL", resolved)
                        b.withStyle(SpanStyle(color = p.blue, textDecoration = TextDecoration.Underline)) {
                            appendList(inline.children)
                        }
                        b.pop()
                    } else {
                        appendList(inline.children)
                    }
                }
                is Markdown.Inline.Image -> b.append(inline.alt.ifBlank { "图片" })
            }
        }
    }
    appendList(inlines)
}