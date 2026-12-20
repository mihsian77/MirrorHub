package io.github.mihsian77.mirrorhub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 方形作者头像：能加载就显示 GitHub 头像，网络不通或没图就退回名字首字印章。 */
@Composable
fun MirrorAvatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val p = LocalLedger.current
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(initialValue = AvatarCache.peek(url), key1 = url) {
        if (url.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) { AvatarCache.load(context, url) }?.asImageBitmap()
    }
    Box(
        modifier = modifier
            .size(size)
            .background(p.bg2)
            .border(1.dp, p.frame),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                initialOf(name),
                color = p.text,
                fontSize = (size.value * 0.38f).coerceIn(12f, 32f).sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

private fun initialOf(name: String): String {
    val clean = name.trim().trimStart('@')
    return clean.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
}

/** 头像只放内存 + 应用 cacheDir，不占用户下载目录，也不进备份 */
private object AvatarCache {
    private const val MAX_BYTES = 2_000_000
    private val memory = object : LruCache<String, Bitmap>(6 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private fun fileOf(context: Context, url: String): File =
        File(File(context.cacheDir, "avatars"), Integer.toHexString(url.hashCode()) + ".img")

    fun peek(url: String?): ImageBitmap? = url?.let { memory.get(it)?.asImageBitmap() }

    fun load(context: Context, url: String): Bitmap? {
        memory.get(url)?.let { return it }
        val file = fileOf(context, url)
        val cached = if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
        if (cached != null) {
            memory.put(url, cached)
            return cached
        }
        val bytes = download(url) ?: return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        memory.put(url, bitmap)
        runCatching {
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
        return bitmap
    }

    private fun download(url: String): ByteArray? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 5_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("User-Agent", "MirrorHub-Client")
            conn.setRequestProperty("Accept", "image/*")
            if (conn.responseCode !in 200..299) return null
            if (conn.contentLengthLong > MAX_BYTES) return null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}