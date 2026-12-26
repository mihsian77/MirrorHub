package com.mirrorhub.android

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * 仓库 README 用的轻量 Markdown 解析器。
 *
 * 目标是 GitHub README 常见写法：GFM 标题、段落、列表/任务列表、表格、引用、代码块、
 * 链接/图片、删除线、折叠 details、picture/img/a/br 基础 HTML。只产出 AST，不保留原始 HTML，
 * 渲染时无法执行脚本或事件属性。
 */
object Markdown {

    enum class Align { LEFT, CENTER, RIGHT }

    sealed interface Inline {
        data class Text(val text: String) : Inline
        data class Code(val text: String) : Inline
        data class Emph(val children: List<Inline>) : Inline
        data class Strong(val children: List<Inline>) : Inline
        data class Strike(val children: List<Inline>) : Inline
        data class Link(val url: String, val children: List<Inline>, val title: String? = null) : Inline
        data class Image(val url: String, val alt: String, val title: String? = null) : Inline
        data object Break : Inline
    }

    data class ListItem(val blocks: List<Block>, val checked: Boolean? = null)

    sealed interface Block {
        data class Heading(val level: Int, val inlines: List<Inline>) : Block
        data class Paragraph(val inlines: List<Inline>) : Block
        data class CodeBlock(val language: String?, val code: String) : Block
        data class Quote(val blocks: List<Block>) : Block
        data class ListBlock(val ordered: Boolean, val start: Int, val items: List<ListItem>) : Block
        data class Table(
            val headers: List<List<Inline>>,
            val aligns: List<Align>,
            val rows: List<List<List<Inline>>>,
        ) : Block
        data class Details(val summary: List<Inline>, val blocks: List<Block>) : Block
        data object Rule : Block
    }

    data class Document(val blocks: List<Block>)

    private val fenceOpen = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
    private val heading = Regex("^ {0,3}(#{1,6})\\s+(.*?)(?:\\s+#+\\s*)?$")
    private val rule = Regex("^ {0,3}((\\*\\s*){3,}|(-\\s*){3,}|(_\\s*){3,})$")
    private val listMarker = Regex("^(\\s*)([-+*]|\\d{1,9}[.)])\\s+(.*)$")
    private val tableDelimiterCell = Regex("^:?-{1,}:?$")
    private val setextUnderline = Regex("^ {0,3}(=+|-+)\\s*$")

    fun parse(source: String): Document {
        val clean = source.replace("\r\n", "\n").replace("\r", "\n").removePrefix("\uFEFF")
        val prepared = preprocessOutsideCode(clean)
        return Document(parseBlocks(prepared.lines()))
    }

    // ---------- HTML 预处理（代码块内原样跳过） ----------

    private fun preprocessOutsideCode(source: String): String {
        val lines = source.lines()
        val out = StringBuilder()
        val textBuf = mutableListOf<String>()
        var fence: String? = null

        fun flushText() {
            if (textBuf.isEmpty()) return
            val chunk = processHtml(textBuf.joinToString("\n"))
            if (chunk.isNotBlank()) {
                if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
                out.append(chunk)
                if (!out.endsWith("\n")) out.append('\n')
            }
            textBuf.clear()
        }

        for (line in lines) {
            val m = fenceOpen.find(line)
            if (fence == null) {
                if (m != null) {
                    flushText()
                    fence = m.groupValues[1].take(1).repeat(m.groupValues[1].length)
                    out.append(line).append('\n')
                } else {
                    textBuf.add(line)
                }
            } else {
                out.append(line).append('\n')
                val close = Regex("^ {0,3}" + Regex.escape(fence.take(1)) + "{" + fence.length + ",}\\s*$")
                if (close.matches(line)) fence = null
            }
        }
        flushText()
        return out.toString()
    }

    private fun processHtml(input: String): String {
        var s = input
        // 整块丢弃的标签及内容
        listOf("script", "style", "iframe", "object", "embed", "form", "template", "svg").forEach { tag ->
            s = Regex("(?is)<$tag\\b[^>]*>.*?</$tag\\s*>").replace(s, "")
        }
        s = Regex("(?s)<!--.*?-->").replace(s, "")

        // details / summary 留给块级解析，属性全部去掉
        s = Regex("(?i)<details\\b[^>]*>").replace(s, "<details>")
        s = Regex("(?i)</details\\s*>").replace(s, "</details>")
        s = Regex("(?i)<summary\\b[^>]*>").replace(s, "<summary>")
        s = Regex("(?i)</summary\\s*>").replace(s, "</summary>")
        s = s.replace(Regex("(?i)<details>"), "\n<details>\n")
            .replace(Regex("(?i)</details>"), "\n</details>\n")

        // <picture> 取内部 <img>；没有就取 source srcset
        s = Regex("(?is)<picture\\b[^>]*>(.*?)</picture\\s*>").replace(s) { match ->
            val inner = match.groupValues[1]
            val img = Regex("(?is)<img\\b([^>]*)>").find(inner)
            if (img != null) {
                htmlImgToMarkdown(img.groupValues[1], inner)
            } else {
                val srcset = Regex("(?is)<source\\b[^>]*\\bsrcset\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").find(inner)
                val url = srcset?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.substringBefore(' ')?.trim()
                if (!url.isNullOrBlank()) "![]($url)" else stripTags(inner)
            }
        }

        // img -> markdown image（忽略 onerror 等属性）
        s = Regex("(?is)<img\\b([^>]*)>").replace(s) { htmlImgToMarkdown(it.groupValues[1], "") }

        // a -> markdown link，危险协议退化为纯文本
        s = Regex("(?is)<a\\b([^>]*)>(.*?)</a\\s*>").replace(s) { match ->
            val attrs = parseAttrs(match.groupValues[1])
            val href = decodeEntities(attrs["href"].orEmpty()).trim()
            val inner = match.groupValues[2].trim()
            if (inner.isNotEmpty() && href.isNotEmpty() && isLinkSchemeSafe(href)) {
                "[$inner](${escapeDestination(href)})"
            } else {
                inner
            }
        }

        // 常见行内格式标签
        s = Regex("(?i)<br\\s*/?>").replace(s, "  \n")
        s = s.replace(Regex("(?i)</?(strong|b)\\b[^>]*>"), "**")
        s = s.replace(Regex("(?i)</?(em|i)\\b[^>]*>"), "*")
        s = s.replace(Regex("(?i)</?(del|s|strike)\\b[^>]*>"), "~~")
        s = s.replace(Regex("(?i)</?(sub|sup|kbd|u|mark|span|p|div|center|small|big|font|section|article|header|footer|table|thead|tbody|tr|td|th|ul|ol|li)\\b[^>]*>"), "")

        // 其余裸露标签删除，但保留 Markdown 自动链接 <https://...> / <a@b.c> 与 details/summary 块标记
        s = Regex("<[^>\\n]+>").replace(s) { match ->
            val inner = match.value.substring(1, match.value.length - 1).trim()
            if (isAutolinkLiteral(inner)) match.value
            else if (inner.lowercase(Locale.US) in setOf("details", "/details", "summary", "/summary")) match.value
            else ""
        }
        return s
    }

    private fun htmlImgToMarkdown(attrText: String, fallbackInner: String): String {
        val attrs = parseAttrs(attrText)
        val src = decodeEntities(attrs["src"].orEmpty()).trim()
            .ifBlank { Regex("(?is)<source\\b[^>]*\\bsrcset\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").find(fallbackInner)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.substringBefore(' ')?.trim().orEmpty() }
        if (src.isEmpty()) return decodeEntities(attrs["alt"].orEmpty())
        val alt = decodeEntities(attrs["alt"].orEmpty()).replace("[", "\\[").replace("]", "\\]")
        val title = decodeEntities(attrs["title"].orEmpty())
        val titlePart = if (title.isNotBlank()) " \"${title.replace("\"", "\\\"")}\"" else ""
        return "![$alt](${escapeDestination(src)}$titlePart)"
    }

    private fun parseAttrs(text: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        val regex = Regex("(?is)([a-zA-Z_:][-a-zA-Z0-9_:.]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))")
        for (m in regex.findAll(text)) {
            val name = m.groupValues[1].lowercase(Locale.US)
            val value = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
            out[name] = value
        }
        return out
    }

    private fun escapeDestination(url: String): String {
        var s = url.replace(" ", "%20")
        s = s.replace("(", "%28").replace(")", "%29")
        return s
    }

    private fun isLinkSchemeSafe(raw: String): Boolean {
        val s = raw.trim().lowercase(Locale.US)
        if (s.startsWith("javascript:") || s.startsWith("vbscript:") || s.startsWith("file:") ||
            s.startsWith("data:") || s.startsWith("intent:") || s.startsWith("content:")) return false
        return true
    }

    private fun isAutolinkLiteral(inner: String): Boolean {
        val s = inner.trim()
        if (s.startsWith("http://", true) || s.startsWith("https://", true) || s.startsWith("mailto:", true)) return true
        return Regex("^[^\\s<>@]+@[^\\s<>@]+\\.[^\\s<>@]+$").matches(s)
    }

    private fun stripTags(s: String): String = Regex("<[^>]+>").replace(s, "")

    private fun parseBlocks(lines: List<String>): List<Block> {
        val out = mutableListOf<Block>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) { i++; continue }

            // details 块
            if (line.trim().equals("<details>", ignoreCase = true)) {
                var depth = 1
                var j = i + 1
                while (j < lines.size && depth > 0) {
                    val l = lines[j].trim().lowercase(Locale.US)
                    if (l.startsWith("<details>")) depth++
                    if (l.startsWith("</details>")) depth--
                    if (depth == 0) break
                    j++
                }
                val inner = lines.subList(i + 1, minOf(j, lines.size)).joinToString("\n")
                val summaryMatch = Regex("(?is)<summary>(.*?)</summary>").find(inner)
                val summaryRaw = summaryMatch?.groupValues?.get(1)?.trim().orEmpty()
                val body = if (summaryMatch != null) inner.replaceRange(summaryMatch.range, "") else inner
                val summary = if (summaryRaw.isBlank()) listOf(Inline.Text("详情")) else parseInlines(summaryRaw)
                out.add(Block.Details(summary, parseBlocks(body.lines())))
                i = if (j < lines.size) j + 1 else lines.size
                continue
            }

            // fenced code
            val fence = fenceOpen.find(line)
            if (fence != null) {
                val marker = fence.groupValues[1]
                val lang = fence.groupValues[2].trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotBlank() }
                val closeRegex = Regex("^ {0,3}" + Regex.escape(marker.take(1)) + "{" + marker.length + ",}\\s*$")
                val buf = mutableListOf<String>()
                var j = i + 1
                while (j < lines.size && !closeRegex.matches(lines[j])) {
                    buf.add(lines[j])
                    j++
                }
                out.add(Block.CodeBlock(lang, buf.joinToString("\n")))
                i = if (j < lines.size) j + 1 else lines.size
                continue
            }

            // ATX heading
            val hm = heading.find(line)
            if (hm != null) {
                out.add(Block.Heading(hm.groupValues[1].length, parseInlines(hm.groupValues[2].trim())))
                i++
                continue
            }

            // setext heading（当前行 + 下一行 === / ---）；当前行本身是块级标记时不抢列表/引用/分隔线
            val setextBlocked = line.trim().equals("<details>", ignoreCase = true) ||
                fenceOpen.matches(line) || heading.matches(line) || rule.matches(line) ||
                listMarker.matches(line) || Regex("^ {0,3}>").containsMatchIn(line) ||
                line.trimStart().startsWith("|")
            if (!setextBlocked && i + 1 < lines.size && setextUnderline.matches(lines[i + 1])) {
                val level = if (lines[i + 1].trim().startsWith("=")) 1 else 2
                out.add(Block.Heading(level, parseInlines(line.trim())))
                i += 2
                continue
            }

            // horizontal rule（先于列表判断，避免 --- 被当成列表）
            if (rule.matches(line)) {
                out.add(Block.Rule)
                i++
                continue
            }

            // blockquote
            if (Regex("^ {0,3}>").containsMatchIn(line)) {
                val buf = mutableListOf<String>()
                var j = i
                while (j < lines.size) {
                    val m = Regex("^ {0,3}>\\s?(.*)$").find(lines[j])
                    if (m != null) {
                        buf.add(m.groupValues[1])
                        j++
                    } else if (lines[j].isBlank() || isBlockStart(lines, j)) {
                        break
                    } else {
                        // 惰性续行，只有下一行不是新的块时并入引用
                        buf.add(lines[j])
                        j++
                    }
                }
                out.add(Block.Quote(parseBlocks(buf)))
                i = j
                continue
            }

            // list
            val lm = listMarker.find(line)
            if (lm != null) {
                val ordered = lm.groupValues[2].firstOrNull()?.isDigit() == true
                val indent = lm.groupValues[1].length
                val (block, next) = parseList(lines, i, indent, ordered)
                out.add(block)
                i = next
                continue
            }

            // table
            if (line.contains('|') && i + 1 < lines.size && isTableDelimiter(lines[i + 1])) {
                val table = parseTable(lines, i)
                if (table != null) {
                    out.add(table.first)
                    i = table.second
                    continue
                }
            }

            // paragraph：收集到空行或下一个块起点
            val para = mutableListOf<String>()
            para.add(line.trimStart())
            var j = i + 1
            while (j < lines.size) {
                val l = lines[j]
                if (l.isBlank()) break
                if (isBlockStart(lines, j)) break
                para.add(l.trimStart())
                j++
            }
            out.add(Block.Paragraph(parseInlines(para.joinToString("\n"))))
            i = j
        }
        return out
    }

    private fun isBlockStart(lines: List<String>, i: Int): Boolean {
        val line = lines[i]
        if (line.isBlank()) return true
        if (fenceOpen.matches(line)) return true
        if (heading.matches(line)) return true
        if (line.trim().equals("<details>", ignoreCase = true)) return true
        if (rule.matches(line)) return true
        if (Regex("^ {0,3}>").containsMatchIn(line)) return true
        if (listMarker.matches(line)) return true
        if (line.contains('|') && i + 1 < lines.size && isTableDelimiter(lines[i + 1])) return true
        return false
    }

    private fun parseList(lines: List<String>, start: Int, baseIndent: Int, ordered: Boolean): Pair<Block, Int> {
        val items = mutableListOf<ListItem>()
        var i = start
        var startNumber = 1
        val startMatch = listMarker.find(lines[start])
        if (ordered) startNumber = startMatch?.groupValues?.get(2)?.dropLast(1)?.toIntOrNull() ?: 1

        while (i < lines.size) {
            val m = listMarker.find(lines[i]) ?: break
            val indent = m.groupValues[1].length
            val isOrdered = m.groupValues[2].firstOrNull()?.isDigit() == true
            if (indent != baseIndent || isOrdered != ordered) break
            val firstLine = m.groupValues[3]
            val markerWidth = m.groupValues[1].length + m.groupValues[2].length + 1
            val contentIndent = markerWidth
            val itemLines = mutableListOf(firstLine)
            var j = i + 1
            var sawBlank = false
            while (j < lines.size) {
                val l = lines[j]
                if (l.isBlank()) {
                    sawBlank = true
                    itemLines.add("")
                    j++
                    continue
                }
                val nextMarker = listMarker.find(l)
                val nextIndent = l.length - l.trimStart().length
                if (nextMarker != null && nextIndent == baseIndent) break
                if (nextIndent > baseIndent) {
                    // 续行或嵌套块：去掉最多 contentIndent 个前导空格
                    val strip = minOf(contentIndent, nextIndent)
                    itemLines.add(l.drop(strip))
                    sawBlank = false
                    j++
                    continue
                }
                // 未缩进的非列表续行：有空行、遇到其他块起点或同级列表标记时结束列表
                if (sawBlank || nextMarker != null || isBlockStart(lines, j)) break
                itemLines.add(l.trimStart())
                j++
            }
            while (itemLines.lastOrNull()?.isBlank() == true) itemLines.removeAt(itemLines.lastIndex)
            var checked: Boolean? = null
            if (itemLines.isNotEmpty()) {
                val task = Regex("^\\[([ xX])]\\s+(.*)$").find(itemLines[0])
                if (task != null) {
                    checked = task.groupValues[1].equals("x", ignoreCase = true)
                    itemLines[0] = task.groupValues[2]
                }
            }
            items.add(ListItem(parseBlocks(itemLines), checked))
            i = j
            if (i >= lines.size) break
            val nm = listMarker.find(lines[i]) ?: break
            val nIndent = nm.groupValues[1].length
            val nOrdered = nm.groupValues[2].firstOrNull()?.isDigit() == true
            if (nIndent != baseIndent || nOrdered != ordered) break
        }
        return Block.ListBlock(ordered, startNumber, items) to i
    }

    private fun isTableDelimiter(line: String): Boolean {
        if (!line.contains('-')) return false
        val cells = splitTableRow(line)
        if (cells.isEmpty()) return false
        return cells.all { tableDelimiterCell.matches(it.trim()) }
    }

    private fun splitTableRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var escaped = false
        for (c in s) {
            when {
                escaped -> { cur.append(c); escaped = false }
                c == '\\' -> { cur.append(c); escaped = true }
                c == '|' -> { cells.add(cur.toString().trim()); cur.clear() }
                else -> cur.append(c)
            }
        }
        cells.add(cur.toString().trim())
        return cells
    }

    private fun parseTable(lines: List<String>, start: Int): Pair<Block, Int>? {
        val headersRaw = splitTableRow(lines[start])
        val delimiterRaw = splitTableRow(lines[start + 1])
        val cols = maxOf(headersRaw.size, delimiterRaw.size)
        if (cols == 0) return null
        val aligns = (0 until cols).map { idx ->
            val cell = delimiterRaw.getOrNull(idx)?.trim().orEmpty()
            when {
                cell.startsWith(":") && cell.endsWith(":") -> Align.CENTER
                cell.endsWith(":") -> Align.RIGHT
                else -> Align.LEFT
            }
        }
        val headers = (0 until cols).map { idx -> parseInlines(headersRaw.getOrNull(idx).orEmpty()) }
        val rows = mutableListOf<List<List<Inline>>>()
        var i = start + 2
        while (i < lines.size) {
            val l = lines[i]
            if (l.isBlank() || !l.contains('|')) break
            val cells = splitTableRow(l)
            rows.add((0 until cols).map { idx -> parseInlines(cells.getOrNull(idx).orEmpty()) })
            i++
        }
        return Block.Table(headers, aligns, rows) to i
    }

    // ---------- 行内解析 ----------

    private fun parseInlines(src: String): List<Inline> {
        val out = mutableListOf<Inline>()
        val buf = StringBuilder()
        var i = 0
        fun flush() {
            if (buf.isNotEmpty()) {
                val t = decodeEntities(buf.toString())
                if (t.isNotEmpty()) out.add(Inline.Text(t))
                buf.clear()
            }
        }
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && i + 1 < src.length && src[i + 1] in "\\`*_{}[]()#+-.!~|<>") {
                buf.append(src[i + 1])
                i += 2
                continue
            }
            if (c == '`') {
                var ticks = 0
                while (i + ticks < src.length && src[i + ticks] == '`') ticks++
                val delimiter = "`".repeat(ticks)
                val close = src.indexOf(delimiter, i + ticks)
                if (close > i + ticks) {
                    flush()
                    var code = src.substring(i + ticks, close).replace("\n", " ")
                    if (code.length >= 2 && code.startsWith(" ") && code.endsWith(" ") && code.isNotBlank()) {
                        code = code.substring(1, code.length - 1)
                    }
                    out.add(Inline.Code(code))
                    i = close + ticks
                    continue
                }
            }
            if (c == '!' && i + 1 < src.length && src[i + 1] == '[') {
                val parsed = parseLinkAt(src, i + 1, image = true)
                if (parsed != null) {
                    flush()
                    out.add(parsed.first)
                    i = parsed.second
                    continue
                }
            }
            if (c == '[') {
                val parsed = parseLinkAt(src, i, image = false)
                if (parsed != null) {
                    flush()
                    out.add(parsed.first)
                    i = parsed.second
                    continue
                }
            }
            if (c == '<') {
                val close = src.indexOf('>', i + 1)
                if (close > i + 1) {
                    val inner = src.substring(i + 1, close).trim()
                    val auto = autolink(inner)
                    if (auto != null) {
                        flush()
                        out.add(auto)
                        i = close + 1
                        continue
                    }
                }
            }
            if (c == '\n') {
                // 行尾两空格或反斜杠是硬换行；否则按 GitHub 规则当空格
                val hard = buf.length >= 2 && buf.endsWith("  ") || (buf.isNotEmpty() && buf.last() == '\\')
                if (buf.endsWith("  ")) {
                    while (buf.endsWith(" ")) buf.deleteCharAt(buf.length - 1)
                } else if (buf.isNotEmpty() && buf.last() == '\\') {
                    buf.deleteCharAt(buf.length - 1)
                }
                flush()
                if (hard) out.add(Inline.Break) else if (out.lastOrNull() !is Inline.Break) out.add(Inline.Text(" "))
                i++
                while (i < src.length && (src[i] == ' ' || src[i] == '\t')) i++
                continue
            }
            if (c == '*' || c == '_' || c == '~') {
                val delim = when {
                    c == '~' && i + 1 < src.length && src[i + 1] == '~' -> "~~"
                    c != '~' && i + 1 < src.length && src[i + 1] == c -> c.toString().repeat(2)
                    c != '~' -> c.toString()
                    else -> null
                }
                if (delim != null) {
                    val openOk = delimiterCanOpen(src, i, delim)
                    val close = if (openOk) findClosingDelimiter(src, i + delim.length, delim) else -1
                    if (close >= 0) {
                        flush()
                        val inner = parseInlines(src.substring(i + delim.length, close))
                        val node = when {
                            delim == "~~" -> Inline.Strike(inner)
                            delim.length == 2 -> Inline.Strong(inner)
                            else -> Inline.Emph(inner)
                        }
                        out.add(node)
                        i = close + delim.length
                        continue
                    }
                }
            }
            if (c == '&') {
                val m = Regex("^&(?:#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});").find(src.substring(i))
                if (m != null) {
                    buf.append(decodeEntities(m.value))
                    i += m.value.length
                    continue
                }
            }
            buf.append(c)
            i++
        }
        flush()
        return mergeText(out)
    }

    private fun mergeText(items: List<Inline>): List<Inline> {
        val out = mutableListOf<Inline>()
        for (item in items) {
            if (item is Inline.Text && out.lastOrNull() is Inline.Text) {
                val prev = out.removeAt(out.lastIndex) as Inline.Text
                out.add(Inline.Text(prev.text + item.text))
            } else if (item !is Inline.Text || item.text.isNotEmpty()) {
                out.add(item)
            }
        }
        return out
    }

    private fun delimiterCanOpen(src: String, idx: Int, delim: String): Boolean {
        if (idx + delim.length >= src.length) return false
        val next = src[idx + delim.length]
        if (next.isWhitespace()) return false
        if (delim.startsWith("_")) {
            val prev = src.getOrNull(idx - 1)
            if (prev != null && prev.isLetterOrDigit()) return false
        }
        return true
    }

    private fun findClosingDelimiter(src: String, from: Int, delim: String): Int {
        var j = from
        while (j <= src.length - delim.length) {
            if (src[j] == '\\') { j += 2; continue }
            if (src[j] == '`') {
                var ticks = 0
                while (j + ticks < src.length && src[j + ticks] == '`') ticks++
                val close = src.indexOf("`".repeat(ticks), j + ticks)
                j = if (close > 0) close + ticks else j + ticks
                continue
            }
            if (src.startsWith(delim, j)) {
                val before = src.getOrNull(j - 1)
                val after = src.getOrNull(j + delim.length)
                val okBefore = before != null && !before.isWhitespace()
                val okAfter = if (delim.startsWith("_")) after == null || !after.isLetterOrDigit() else true
                // 强/强调闭合处不能紧跟同字符，避免 ** 内层提前关闭
                val sameRun = after == delim.first()
                if (okBefore && okAfter && !(delim.length == 1 && sameRun)) return j
            }
            j++
        }
        return -1
    }

    private fun parseLinkAt(src: String, bracketStart: Int, image: Boolean): Pair<Inline, Int>? {
        var depth = 0
        var close = -1
        var i = bracketStart
        while (i < src.length) {
            val c = src[i]
            if (c == '\\') { i += 2; continue }
            if (c == '`') {
                var ticks = 0
                while (i + ticks < src.length && src[i + ticks] == '`') ticks++
                val end = src.indexOf("`".repeat(ticks), i + ticks)
                i = if (end > 0) end + ticks else i + ticks
                continue
            }
            if (c == '[') depth++
            else if (c == ']') {
                depth--
                if (depth == 0) { close = i; break }
            }
            i++
        }
        if (close < 0 || close + 1 >= src.length || src[close + 1] != '(') return null
        var j = close + 2
        while (j < src.length && src[j].isWhitespace()) j++
        if (j >= src.length) return null
        val dest = StringBuilder()
        if (src[j] == '<') {
            j++
            while (j < src.length && src[j] != '>' && src[j] != '\n') { dest.append(src[j]); j++ }
            if (j >= src.length || src[j] != '>') return null
            j++
        } else {
            var paren = 0
            while (j < src.length) {
                val c = src[j]
                if (c == '\\' && j + 1 < src.length) { dest.append(src[j + 1]); j += 2; continue }
                if (c == '(') { paren++; dest.append(c); j++; continue }
                if (c == ')') {
                    if (paren == 0) break
                    paren--; dest.append(c); j++; continue
                }
                if (c.isWhitespace() && paren == 0) break
                dest.append(c)
                j++
            }
        }
        while (j < src.length && src[j].isWhitespace()) j++
        var title: String? = null
        if (j < src.length && (src[j] == '"' || src[j] == '\'' || src[j] == '(')) {
            val endChar = if (src[j] == '(') ')' else src[j]
            j++
            val t = StringBuilder()
            while (j < src.length && src[j] != endChar) {
                if (src[j] == '\\' && j + 1 < src.length) { t.append(src[j + 1]); j += 2; continue }
                t.append(src[j]); j++
            }
            if (j >= src.length) return null
            title = t.toString()
            j++
            while (j < src.length && src[j].isWhitespace()) j++
        }
        if (j >= src.length || src[j] != ')') return null
        val url = decodeEntities(dest.toString().trim())
        if (url.isEmpty()) return null
        val label = src.substring(bracketStart + 1, close)
        val inline = if (image) {
            Inline.Image(url, plainTextOf(parseInlines(label)), title)
        } else {
            Inline.Link(url, parseInlines(label), title)
        }
        return inline to (j + 1)
    }

    private fun plainTextOf(inlines: List<Inline>): String = buildString {
        for (inline in inlines) {
            when (inline) {
                is Inline.Text -> append(inline.text)
                is Inline.Code -> append(inline.text)
                is Inline.Emph -> append(plainTextOf(inline.children))
                is Inline.Strong -> append(plainTextOf(inline.children))
                is Inline.Strike -> append(plainTextOf(inline.children))
                is Inline.Link -> append(plainTextOf(inline.children))
                is Inline.Image -> append(inline.alt)
                Inline.Break -> append(' ')
            }
        }
    }

    private fun autolink(inner: String): Inline? {
        val s = inner.trim()
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) {
            return Inline.Link(s, listOf(Inline.Text(s)))
        }
        if (s.startsWith("mailto:", true)) {
            val addr = s.substringAfter(':')
            return Inline.Link(s, listOf(Inline.Text(addr)))
        }
        if (Regex("^[^\\s<>@]+@[^\\s<>@]+\\.[^\\s<>@]+$").matches(s)) {
            return Inline.Link("mailto:$s", listOf(Inline.Text(s)))
        }
        return null
    }

    // ---------- 实体与 URL 工具 ----------

    fun decodeEntities(input: String): String {
        if (!input.contains('&')) return input
        var s = input
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        s = Regex("&#(\\d{1,7});").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        s = Regex("&#x([0-9a-fA-F]{1,6});").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return s
    }
}

/** README 里相对路径与链接的解析/安全校验，供 UI 渲染时使用。 */
object MarkdownUrls {

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val privateHostPatterns = listOf(
        Regex("^localhost$", RegexOption.IGNORE_CASE),
        Regex("\\.localhost$", RegexOption.IGNORE_CASE),
        Regex("^127\\."),
        Regex("^10\\."),
        Regex("^192\\.168\\."),
        Regex("^169\\.254\\."),
        Regex("^0\\.0\\.0\\.0$"),
        Regex("^\\[?::1]?$"),
        Regex("^\\[?f[cd][0-9a-f]{0,2}:"),
        Regex("^\\[?fe[89ab][0-9a-f]?:"),
    )

    /** 解析 README 里的链接；拒绝 javascript/data/file/intent 等协议，返回可点击的地址。 */
    fun resolveLink(raw: String, owner: String, repo: String, branch: String): String? {
        val clean = raw.trim().let(Markdown::decodeEntities)
        if (clean.isEmpty()) return null
        if (clean.startsWith("#")) return clean
        val absolute = toAbsolute(clean, owner, repo, branch, image = false) ?: return null
        val scheme = absolute.substringBefore(':', "").lowercase(Locale.US)
        if (scheme !in setOf("http", "https", "mailto")) return null
        if (scheme != "mailto" && !isSafeHttpUrl(absolute)) return null
        return absolute
    }

    /** 解析 README 里的图片地址；相对路径按默认分支 raw 地址补齐。 */
    fun resolveImage(raw: String, owner: String, repo: String, branch: String): String? {
        val clean = raw.trim().let(Markdown::decodeEntities)
        if (clean.isEmpty()) return null
        val absolute = toAbsolute(clean, owner, repo, branch, image = true) ?: return null
        if (!isAllowedRemoteImage(absolute)) return null
        return absolute
    }

    fun isAllowedRemoteImage(url: String): Boolean {
        if (!isSafeHttpUrl(url)) return false
        val host = hostOf(url)?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        if (host.isBlank()) return false
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
        if (privateHostPatterns.any { it.containsMatchIn(host) }) return false
        if (isPrivateIpv4(host)) return false
        return true
    }

    private fun isSafeHttpUrl(url: String): Boolean {
        val u = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = u.scheme?.lowercase(Locale.US) ?: return false
        if (scheme != "http" && scheme != "https") return false
        if (u.host.isNullOrBlank()) return false
        if (u.userInfo != null) return false
        return true
    }

    private fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()

    private fun isPrivateIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4 || parts.any { it.toIntOrNull() == null }) return false
        val a = parts[0].toInt()
        val b = parts[1].toInt()
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
            (a == 169 && b == 254) || (a == 100 && b in 64..127) || a == 0
    }

    private fun toAbsolute(raw: String, owner: String, repo: String, branch: String, image: Boolean): String? {
        if (raw.any { it == '\u0000' || it == '\n' || it == '\r' }) return null
        if (raw.startsWith("//")) return "https:$raw"
        if (schemeRegex.containsMatchIn(raw)) {
            val scheme = raw.substringBefore(':').lowercase(Locale.US)
            return if (scheme == "http" || scheme == "https" || scheme == "mailto") raw else null
        }
        if (raw.startsWith("#")) return raw
        val suffixIdx = raw.indexOfFirst { it == '?' || it == '#' }
        val pathPart = if (suffixIdx >= 0) raw.substring(0, suffixIdx) else raw
        val suffix = if (suffixIdx >= 0) raw.substring(suffixIdx) else ""
        val rootRelative = pathPart.startsWith("/")
        val normalizedPath = normalizePath(pathPart.removePrefix("/"))
        val encodedPath = normalizedPath.split('/').joinToString("/") { encodePathSegment(it) }
        return if (rootRelative) {
            "https://github.com/$encodedPath$suffix"
        } else if (image) {
            "https://raw.githubusercontent.com/${encodePathSegment(owner)}/${encodePathSegment(repo)}/${encodePathSegment(branch)}/$encodedPath$suffix"
        } else {
            "https://github.com/${encodePathSegment(owner)}/${encodePathSegment(repo)}/blob/${encodePathSegment(branch)}/${encodedPath}$suffix"
        }
    }

    private fun normalizePath(path: String): String {
        val out = ArrayDeque<String>()
        for (seg in path.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (out.isNotEmpty()) out.removeLast()
                else -> out.addLast(seg)
            }
        }
        return out.joinToString("/")
    }

    private fun encodePathSegment(seg: String): String {
        if (seg.isEmpty()) return ""
        val safeChars = Regex("^[A-Za-z0-9._~!$&'()*+,;=:@%-]+$").matches(seg)
        val validPercent = !Regex("%(?![0-9A-Fa-f]{2})").containsMatchIn(seg)
        if (safeChars && validPercent) return seg
        return URLEncoder.encode(seg, "UTF-8").replace("+", "%20").replace("%2F", "/")
    }
}