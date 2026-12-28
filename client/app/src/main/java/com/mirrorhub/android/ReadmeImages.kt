package com.mirrorhub.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * README 图片加载器：内存 + 磁盘缓存、SVG 栅格化、并发限流，绝不带 GitHub Token。
 * 图片只接受 http/https 公网地址；网络请求最多 4 次重定向，每跳重新校验主机。
 */
internal object ReadmeImageLoader {

    private const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_REDIRECTS = 4
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val MAX_BITMAP_DIM = 1600
    private const val MAX_SOURCE_PIXELS = 36_000_000L
    private const val MEMORY_CACHE_KB = 16 * 1024
    private const val DISK_CACHE_BYTES = 24L * 1024 * 1024

    private val permits = Semaphore(4)
    private val diskLock = Any()

    private val memoryCache = object : LruCache<String, Bitmap>(MEMORY_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    /** 把 README 里 raw.githubusercontent.com 的图片地址改成可用镜像地址，直连作兜底。 */
    fun mirrorUrls(url: String, nodes: List<NodeRow>): List<String> {
        if (url.contains('?') || url.contains('#')) return emptyList()
        val parsed = runCatching { GitHubUrl.parse(url) }.getOrNull() ?: return emptyList()
        if (parsed.kind != GitHubUrl.Kind.RAW) return emptyList()
        if (parsed.original.trimEnd('/') != url.trimEnd('/')) return emptyList()
        return nodes.asSequence()
            .filter { it.ok != false && (it.capabilities.isEmpty() || it.capabilities.contains("raw")) }
            .sortedBy { it.latencyMs ?: it.poolLatencyMs ?: Int.MAX_VALUE }
            .take(2)
            .mapNotNull { node -> runCatching { LinkBuilder.build(node.url, node.urlTemplate, parsed) }.getOrNull() }
            .filter { it != url && (it.startsWith("https://") || it.startsWith("http://")) }
            .distinct()
            .toList()
    }

    suspend fun load(
        context: Context,
        url: String,
        mirrors: List<String>,
        maxWidthPx: Int,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val safeUrl = url.takeIf { MarkdownUrls.isAllowedRemoteImage(it) } ?: return@withContext null
        val cacheKey = "$safeUrl@${maxWidthPx.coerceIn(64, 1600)}"
        memoryCache.get(cacheKey)?.let { return@withContext it.asImageBitmap() }

        val bytes = permits.withPermit {
            coroutineContext.ensureActive()
            val cached = readDiskCache(context, safeUrl)
            if (cached != null) {
                cached
            } else {
                val sources = (mirrors + safeUrl).filter { MarkdownUrls.isAllowedRemoteImage(it) }.distinct()
                var fetched: ByteArray? = null
                for (source in sources) {
                    coroutineContext.ensureActive()
                    fetched = runCatching { fetchBytes(source) }.getOrNull()
                    if (fetched != null) break
                }
                if (fetched != null) {
                    writeDiskCache(context, safeUrl, fetched)
                    cleanDiskCache(context)
                }
                fetched
            }
        } ?: return@withContext null

        coroutineContext.ensureActive()
        val bitmap = decode(bytes, maxWidthPx) ?: return@withContext null
        memoryCache.put(cacheKey, bitmap)
        bitmap.asImageBitmap()
    }

    private fun decode(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val isSvg = looksLikeSvg(bytes)
        return runCatching {
            if (isSvg) decodeSvg(bytes) else decodeRaster(bytes, maxWidthPx)
        }.getOrNull()
    }

    private fun looksLikeSvg(bytes: ByteArray): Boolean {
        val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
            .removePrefix("\uFEFF").trimStart()
        return head.startsWith("<svg", ignoreCase = true) ||
            (head.startsWith("<?xml", ignoreCase = true) && head.contains("<svg", ignoreCase = true))
    }

    private fun decodeSvg(bytes: ByteArray): Bitmap? {
        val svg = SVG.getFromInputStream(ByteArrayInputStream(bytes))
        val docW = svg.documentWidth
        val docH = svg.documentHeight
        if (!docW.isFinite() || !docH.isFinite() || docW <= 0f || docH <= 0f) return null
        if (docW > 10_000f || docH > 10_000f) return null
        // 小徽章按 2 倍宽栅格化保证清晰度；大图最多 720px 宽，列表内足够
        val targetW = minOf(maxOf(docW * 2f, 1f), 720f)
        val targetH = targetW * docH / docW
        if (targetH > MAX_BITMAP_DIM) return null
        val w = targetW.toInt().coerceIn(1, MAX_BITMAP_DIM)
        val h = targetH.toInt().coerceIn(1, MAX_BITMAP_DIM)
        svg.setDocumentWidth(w.toFloat())
        svg.setDocumentHeight(h.toFloat())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bitmap))
        return bitmap
    }

    private fun decodeRaster(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null
        if (srcW > MAX_BITMAP_DIM * 4 || srcH > MAX_BITMAP_DIM * 4) return null
        if (srcW.toLong() * srcH.toLong() > MAX_SOURCE_PIXELS) return null
        val targetW = maxWidthPx.coerceIn(64, MAX_BITMAP_DIM)
        var sample = 1
        while (srcW / (sample * 2) >= targetW && srcH / (sample * 2) >= 64) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun fetchBytes(startUrl: String): ByteArray? {
        var current = startUrl
        var redirects = 0
        while (true) {
            if (!isPublicHost(current)) return null
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                setRequestProperty("User-Agent", "MirrorHub-Android")
                useCaches = false
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) return null
                    val next = runCatching { URL(URL(current), location).toString() }.getOrNull() ?: return null
                    if (!MarkdownUrls.isAllowedRemoteImage(next)) return null
                    current = next
                    redirects++
                    continue
                }
                if (code != 200) return null
                val length = conn.contentLengthLong
                if (length > MAX_BYTES) return null
                val stream = conn.inputStream ?: return null
                val bytes = stream.use { readLimited(it, MAX_BYTES) } ?: return null
                if (bytes.isEmpty()) return null
                return bytes
            } finally {
                runCatching { conn.disconnect() }
            }
        }
    }

    /** 域名解析后也不能指向本机 / 内网，避免 README 外部图片被用来探测局域网。 */
    private fun isPublicHost(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.trim().orEmpty()
        if (host.isBlank() || DirectLink.isBlockedHostName(host)) return false
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return false
        return addresses.isNotEmpty() && addresses.none { DirectLink.isBlockedAddress(it) }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun cacheFile(context: Context, url: String): File {
        val dir = File(context.cacheDir, "readme-images").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, hash)
    }

    private fun readDiskCache(context: Context, url: String): ByteArray? = synchronized(diskLock) {
        val file = cacheFile(context, url)
        if (!file.isFile || file.length() <= 0 || file.length() > MAX_BYTES) {
            if (file.exists()) runCatching { file.delete() }
            return null
        }
        runCatching {
            file.setLastModified(System.currentTimeMillis())
            file.readBytes()
        }.getOrNull()
    }

    private fun writeDiskCache(context: Context, url: String, bytes: ByteArray) {
        synchronized(diskLock) {
            runCatching {
                val file = cacheFile(context, url)
                val tmp = File(file.parentFile, "${file.name}.tmp-${System.nanoTime()}")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            }
        }
    }

    private fun cleanDiskCache(context: Context) {
        synchronized(diskLock) {
            runCatching {
                val dir = File(context.cacheDir, "readme-images")
                val files = dir.listFiles()?.filter { it.isFile } ?: return
                var total = files.sumOf { it.length() }
                if (total <= DISK_CACHE_BYTES) return
                for (file in files.sortedBy { it.lastModified() }) {
                    if (total <= DISK_CACHE_BYTES) break
                    val len = file.length()
                    if (file.delete()) total -= len
                }
            }
        }
    }
}