package io.github.mihsian77.mirrorhub

/**
 * Release 正文是 markdown，客户端不渲染排版，只把记号去掉，
 * 免得日志里满是 `**`、反引号和标题井号。要看渲染效果去浏览器。
 */
object Notes {

    private val heading = Regex("^#{1,6}\\s*")
    private val bullet = Regex("^[-*+]\\s+")
    private val rule = Regex("^[-*_]{3,}$")
    private val fence = Regex("^```.*$")
    private val inlineCode = Regex("`([^`]*)`")
    private val link = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")

    fun plain(text: String): String = text
        .replace("\r\n", "\n")
        .lines()
        .map { it.trimEnd() }
        .map { raw ->
            var line = raw.trimStart()
            if (fence.matches(line)) return@map ""
            while (line.startsWith(">")) line = line.removePrefix(">").trimStart()
            line = heading.replace(line, "")
            line = bullet.replace(line, "· ")
            if (rule.matches(line.trim())) "" else line
        }
        .joinToString("\n")
        .replace("**", "")
        .replace("__", "")
        .replace(inlineCode, "$1")
        .replace(link, "$1 $2")
        .trim()
}
