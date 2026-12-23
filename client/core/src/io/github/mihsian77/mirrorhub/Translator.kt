package io.github.mihsian77.mirrorhub

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 英文简介 / 仓库描述 / Release Notes 的中文翻译。
 *
 * 只翻译用户主动点按的公开文字，不自动上传页面。
 * 先用 MyMemory，失败再试 Google 的公开接口；两边都不通就返回 null，界面降级为复制原文。
 */
object Translator {

    /** 长 Release Notes 只译前面这段，避免点一次翻译发几十个请求 */
    const val MAX_CHARS = 2_000

    /** 单次请求的字符上限，两家的免费接口都在 500 字符上下 */
    private const val CHUNK_CHARS = 420

    private val json = Json { ignoreUnknownKeys = true }

    fun translateToZh(
        text: String,
        providers: List<(String) -> String?> = listOf(::fromMyMemory, ::fromGoogle),
    ): String? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val clipped = if (clean.length > MAX_CHARS) clean.take(MAX_CHARS) else clean
        val parts = chunk(clipped, CHUNK_CHARS)
        if (parts.isEmpty()) return null
        val out = StringBuilder()
        for (part in parts) {
            var translated: String? = null
            for (provider in providers) {
                val candidate = runCatching { provider(part) }.getOrNull()
                if (!candidate.isNullOrBlank() && !candidate.equals(part, ignoreCase = true)) {
                    translated = candidate.trim()
                    break
                }
            }
            if (translated.isNullOrBlank()) return null
            if (out.isNotEmpty()) out.append('\n')
            out.append(translated)
        }
        if (clean.length > MAX_CHARS) out.append("\n…（后面还有原文未译）")
        return out.toString()
    }

    /** 按段落切块，单行过长再按句子 / 空格硬切。每一块都不超过 max 个字符。 */
    fun chunk(text: String, max: Int = CHUNK_CHARS): List<String> {
        if (max <= 0) return emptyList()
        val out = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            val s = current.toString().trim()
            if (s.isNotEmpty()) out += s
            current.clear()
        }
        for (line in text.lines()) {
            if (line.length > max) {
                flush()
                var start = 0
                while (start < line.length) {
                    var end = minOf(start + max, line.length)
                    if (end < line.length) {
                        val window = line.substring(start, end)
                        val cut = window.lastIndexOfAny(charArrayOf(' ', '\t', '，', ',', '。', '.', '；', ';', '！', '!', '？', '?'))
                        if (cut > max / 3) end = start + cut + 1
                    }
                    val piece = line.substring(start, end).trim()
                    if (piece.isNotEmpty()) out += piece
                    start = end
                }
            } else {
                if (current.length + line.length + 1 > max) flush()
                if (line.isNotBlank()) {
                    if (current.isNotEmpty()) current.append('\n')
                    current.append(line)
                }
            }
        }
        flush()
        return out
    }

    private fun fromMyMemory(text: String): String? {
        val url = "https://api.mymemory.translated.net/get?q=${enc(text)}&langpair=en|zh-CN"
        val body = get(url, 5_000, 8_000) ?: return null
        return parseMyMemory(body)
    }

    private fun fromGoogle(text: String): String? {
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=zh-CN&dt=t&q=${enc(text)}"
        val body = get(url, 5_000, 8_000) ?: return null
        return parseGoogle(body)
    }

    private fun get(url: String, connectMs: Int, readMs: Int): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = connectMs
            conn.readTimeout = readMs
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            conn.setRequestProperty("Accept", "*/*")
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.use { HttpLimits.readText(it, HttpLimits.MAX_TRANSLATION_BYTES) }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    fun parseMyMemory(body: String): String? {
        val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        if (o["quotaFinished"]?.jsonPrimitive?.booleanOrNull == true) return null
        val status = o["responseStatus"]?.jsonPrimitive?.contentOrNull
        if (status != null && status != "200") return null
        val data = runCatching { o["responseData"]?.jsonObject }.getOrNull() ?: return null
        val text = data["translatedText"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null
        if (text.isEmpty() || text.contains("MYMEMORY WARNING", ignoreCase = true)) return null
        return decodeEntities(text)
    }

    fun parseGoogle(body: String): String? = runCatching {
        val root = json.parseToJsonElement(body).jsonArray
        val segments = root.getOrNull(0)?.jsonArray ?: return null
        val text = segments.mapNotNull { segment ->
            segment.jsonArray.getOrNull(0)?.jsonPrimitive?.contentOrNull
        }.joinToString("").trim()
        text.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** 免费接口偶尔把引号、撇号转成 HTML 实体，译文明面上不能带这些。 */
    fun decodeEntities(input: String): String {
        var s = input
        s = s.replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        s = Regex("&#(\\d+);").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 0..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        s = Regex("&#x([0-9a-fA-F]+);").replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 0..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return s.replace("&amp;", "&")
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}