package com.mirrorhub.android

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.util.zip.ZipFile

/**
 * 从本地 APK 读取的应用身份信息。只解析 ZIP、AndroidManifest 二进制 XML 和签名证书，
 * 不依赖 PackageManager，也不申请包可见性权限。
 */
data class ApkInfo(
    val packageName: String,
    val versionCode: Long? = null,
    val versionName: String? = null,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val permissions: List<String> = emptyList(),
    val label: String? = null,
    val icon: String? = null,
    val signerSha256: String? = null,
    val signerCount: Int = 0,
    val signatureSchemes: List<String> = emptyList(),
    val nativeAbis: List<String> = emptyList(),
    val sizeBytes: Long = 0,
    val fileName: String = "",
) {
    /** 展示用的短指纹，界面上完整 SHA-256 另占一行或复制查看。 */
    val signerShort: String
        get() = signerSha256?.let { if (it.length > 16) it.take(16) + "…" else it } ?: "—"
}

data class ApkInspection(val info: ApkInfo? = null, val error: String? = null)

internal data class ApkManifest(
    val packageName: String,
    val versionCode: Long? = null,
    val versionName: String? = null,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val permissions: List<String> = emptyList(),
    val label: String? = null,
    val icon: String? = null,
)

object ApkInspector {

    private const val MANIFEST_MAX_BYTES = 4 * 1024 * 1024
    private const val SIGNATURE_MAX_BYTES = 2 * 1024 * 1024
    private const val EOCD_SIG = 0x06054b50
    private const val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42"
    private const val APK_SIG_SCHEME_V2 = 0x7109871aL
    private const val APK_SIG_SCHEME_V3 = 0xf05368c0L
    private const val APK_SIG_SCHEME_V31 = 0x1b93ad61L

    fun inspect(file: File): ApkInspection {
        if (!file.exists() || !file.isFile) return ApkInspection(error = "文件不存在")
        if (!file.name.lowercase().endsWith(".apk")) return ApkInspection(error = "不是 APK 文件")
        return try {
            ZipFile(file).use { zip ->
                val manifestEntry = zip.getEntry("AndroidManifest.xml")
                    ?: return ApkInspection(error = "APK 里没有 AndroidManifest.xml")
                val manifestBytes = zip.getInputStream(manifestEntry).use { readLimited(it, MANIFEST_MAX_BYTES) }
                    ?: return ApkInspection(error = "AndroidManifest.xml 过大或读取失败")
                val manifest = parseManifest(manifestBytes)
                val signature = readSignature(file, zip)
                val abis = zip.entries().asSequence()
                    .mapNotNull { entry ->
                        val parts = entry.name.split('/')
                        if (parts.size >= 3 && parts[0] == "lib" && parts[1].isNotBlank()) parts[1] else null
                    }
                    .distinct()
                    .sorted()
                    .toList()
                ApkInspection(
                    info = ApkInfo(
                        packageName = manifest.packageName,
                        versionCode = manifest.versionCode,
                        versionName = manifest.versionName,
                        minSdk = manifest.minSdk,
                        targetSdk = manifest.targetSdk,
                        permissions = manifest.permissions,
                        label = manifest.label,
                        icon = manifest.icon,
                        signerSha256 = signature?.digests?.firstOrNull(),
                        signerCount = signature?.digests?.size ?: 0,
                        signatureSchemes = signature?.schemes ?: emptyList(),
                        nativeAbis = abis,
                        sizeBytes = file.length(),
                        fileName = file.name,
                    )
                )
            }
        } catch (e: Exception) {
            ApkInspection(error = "解析 APK 失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    internal fun parseManifest(bytes: ByteArray): ApkManifest {
        val parsed = AxmlParser(bytes).parse()
        val pkg = parsed.packageName.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("AndroidManifest 缺少包名")
        return parsed.copy(packageName = pkg)
    }

    /** 复制到剪贴板的纯文本摘要；界面和命令行共用同一份字段口径。 */
    fun summary(info: ApkInfo): String = buildString {
        appendLine("应用名：${info.label ?: "—"}")
        appendLine("包名：${info.packageName}")
        appendLine("版本：${info.versionName ?: "—"}（versionCode ${info.versionCode ?: "—"}）")
        appendLine("SDK：最低 ${info.minSdk ?: "—"} / 目标 ${info.targetSdk ?: "—"}")
        appendLine("大小：${Diagnostics.formatBytes(info.sizeBytes)}")
        appendLine("原生 ABIs：${info.nativeAbis.joinToString(" / ").ifBlank { "无" }}")
        appendLine("签名方案：${info.signatureSchemes.joinToString(" / ").ifBlank { "未识别" }}")
        appendLine("签名证书：${info.signerShort}")
        appendLine("签名证书 SHA-256：${info.signerSha256 ?: "未读取到"}")
        appendLine("签名者：${info.signerCount}")
        append("权限：${info.permissions.size} 项")
        info.permissions.forEach { append("\n  · $it") }
    }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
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

    // ---------- 签名证书 ----------

    private data class SignatureInfo(val digests: List<String>, val schemes: List<String>)

    private fun readSignature(file: File, zip: ZipFile): SignatureInfo? {
        val schemes = mutableListOf<String>()
        val block = runCatching { readApkSigningBlock(file) }.getOrNull()
        val blockDigests = block?.let { (id, value) ->
            val parsed = runCatching { parseApkSigSchemeValue(value) }.getOrNull().orEmpty()
            if (parsed.isNotEmpty()) {
                schemes += when (id) {
                    APK_SIG_SCHEME_V2 -> "v2"
                    APK_SIG_SCHEME_V3 -> "v3"
                    APK_SIG_SCHEME_V31 -> "v3.1"
                    else -> "signing-block"
                }
            }
            parsed
        }.orEmpty()

        val v1Digests = runCatching { readV1Certificates(zip) }.getOrNull().orEmpty()
        if (v1Digests.isNotEmpty()) schemes += "v1"

        // 优先使用版本更高的签名块证书；v1 只用于老包或签名块解析失败时的兜底
        val digests = blockDigests.ifEmpty { v1Digests }
        if (digests.isEmpty() && schemes.isEmpty()) return null
        return SignatureInfo(digests.distinct(), schemes)
    }

    private fun readApkSigningBlock(file: File): Pair<Long, ByteArray>? {
        val size = file.length()
        if (size < 32) return null
        val tailLen = minOf(size, 65557L).toInt()
        val tail = ByteArray(tailLen)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(size - tailLen)
            raf.readFully(tail)
        }
        var eocd = -1
        for (i in tail.size - 22 downTo 0) {
            if (le32(tail, i) == EOCD_SIG) {
                val commentLen = le16(tail, i + 20)
                if (i + 22 + commentLen == tail.size) {
                    eocd = i
                    break
                }
            }
        }
        if (eocd < 0) return null
        val cdOffset = le32(tail, eocd + 16).toLong() and 0xFFFFFFFFL
        if (cdOffset < 32 || cdOffset > size) return null
        val footerStart = cdOffset - 24
        if (footerStart < 0) return null
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(footerStart)
            val footer = ByteArray(24)
            raf.readFully(footer)
            val magic = String(footer, 8, 16, Charsets.US_ASCII)
            if (magic != APK_SIG_BLOCK_MAGIC) return null
            val blockSize = le64(footer, 0)
            if (blockSize < 24 || blockSize > cdOffset) return null
            val blockStart = cdOffset - blockSize - 8
            if (blockStart < 0) return null
            raf.seek(blockStart)
            val header = ByteArray(8)
            raf.readFully(header)
            if (le64(header, 0) != blockSize) return null
            val pairsLen = (blockSize - 24).toInt() // 去掉 header 8 + footer 24 前的大小字段？下面按 pairs 区长度算
            if (pairsLen <= 0 || pairsLen > 64 * 1024 * 1024) return null
            val pairs = ByteArray(pairsLen)
            raf.readFully(pairs)
            var p = 0
            while (p + 12 <= pairs.size) {
                val pairLen = le64(pairs, p)
                if (pairLen < 4 || pairLen > (pairs.size - p - 8)) break
                val id = le32(pairs, p + 8).toLong() and 0xFFFFFFFFL
                val valueLen = (pairLen - 4).toInt()
                if (valueLen < 0 || p + 12 + valueLen > pairs.size) break
                val value = pairs.copyOfRange(p + 12, p + 12 + valueLen)
                if (id == APK_SIG_SCHEME_V3 || id == APK_SIG_SCHEME_V31 || id == APK_SIG_SCHEME_V2) {
                    return id to value
                }
                p += 8 + pairLen.toInt()
            }
        }
        return null
    }

    /** 解析 v2/v3 签名块里的 signedData 证书列表，返回每名签名者的证书 SHA-256。 */
    private fun parseApkSigSchemeValue(value: ByteArray): List<String> {
        val digests = mutableListOf<String>()
        val signersLen = le32(value, 0)
        if (signersLen < 4 || signersLen > value.size - 4) return emptyList()
        var p = 4
        val end = 4 + signersLen
        while (p + 4 <= end) {
            val signerLen = le32(value, p)
            if (signerLen <= 0 || p + 4 + signerLen > end) break
            val signerEnd = p + 4 + signerLen
            val signedDataLen = le32(value, p + 4)
            val signedDataStart = p + 8
            if (signedDataLen <= 0 || signedDataStart + signedDataLen > signerEnd) {
                p = signerEnd
                continue
            }
            val signedEnd = signedDataStart + signedDataLen
            val digestsLen = le32(value, signedDataStart)
            if (digestsLen < 0) return emptyList()
            val certsPos = signedDataStart + 4 + digestsLen
            if (certsPos + 4 <= signedEnd) {
                val certsLen = le32(value, certsPos)
                val c = certsPos + 4
                val cEnd = minOf(certsPos + 4 + certsLen, signedEnd)
                if (certsLen > 0 && c + 4 <= cEnd) {
                    val certLen = le32(value, c)
                    if (certLen > 0 && c + 4 + certLen <= cEnd) {
                        // 每名签名者取第一张证书；签名块里的证书就是 DER，直接做 SHA-256
                        val certBytes = value.copyOfRange(c + 4, c + 4 + certLen)
                        digests += sha256Hex(certBytes)
                    }
                }
            }
            p = signerEnd
        }
        return digests
    }

    private fun readV1Certificates(zip: ZipFile): List<String> {
        val entries = zip.entries().asSequence().filter { entry ->
            val n = entry.name.uppercase()
            !entry.isDirectory && n.startsWith("META-INF/") && (
                n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC")
                )
        }.sortedBy { it.name }.toList()
        if (entries.isEmpty()) return emptyList()
        val factory = CertificateFactory.getInstance("X.509")
        val out = mutableListOf<String>()
        for (entry in entries) {
            val bytes = zip.getInputStream(entry).use { readLimited(it, SIGNATURE_MAX_BYTES) } ?: continue
            val cert = runCatching {
                factory.generateCertificate(ByteArrayInputStream(bytes))
            }.getOrNull()
            val digest = if (cert != null) sha256Hex(cert.encoded) else null
            if (digest != null) out += digest
        }
        return out
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    // ---------- 小端读取 ----------

    private fun le16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun le32u(b: ByteArray, off: Int): Long = le32(b, off).toLong() and 0xFFFFFFFFL

    private fun le64(b: ByteArray, off: Int): Long =
        le32u(b, off) or (le32u(b, off + 4) shl 32)
}

/**
 * Android 二进制 XML（AXML）的精简解析器：只读取 manifest/uses-sdk/application/uses-permission
 * 所需字段。面对损坏或恶意构造的输入时按边界检查尽早停止，不抛数组越界。
 */
private class AxmlParser(private val data: ByteArray) {

    private companion object {
        const val CHUNK_XML = 0x0003
        const val CHUNK_STRING_POOL = 0x0001
        const val CHUNK_RESOURCE_MAP = 0x0180
        const val CHUNK_START_ELEMENT = 0x0102
        const val CHUNK_END_ELEMENT = 0x0103
        const val NO_INDEX = 0xFFFFFFFF.toInt()
        const val TYPE_STRING = 0x03
        const val TYPE_FIRST_INT = 0x10
        const val TYPE_LAST_INT = 0x1F

        const val ATTR_VERSION_CODE = 0x0101021b
        const val ATTR_VERSION_NAME = 0x0101021c
        const val ATTR_MIN_SDK = 0x0101020c
        const val ATTR_TARGET_SDK = 0x01010270
        const val ATTR_NAME = 0x01010003
        const val ATTR_LABEL = 0x01010001
        const val ATTR_ICON = 0x01010002
    }

    private var pool: StringPool? = null
    private var resourceIds: IntArray? = null
    private var packageName: String? = null
    private var versionCode: Long? = null
    private var versionName: String? = null
    private var minSdk: Int? = null
    private var targetSdk: Int? = null
    private val permissions = LinkedHashSet<String>()
    private var label: String? = null
    private var icon: String? = null
    private val stack = ArrayList<String>()

    fun parse(): ApkManifest {
        if (data.size < 8) throw IllegalArgumentException("AndroidManifest 太短")
        val rootType = xmlLe16(data, 0)
        if (rootType != CHUNK_XML) throw IllegalArgumentException("AndroidManifest 不是二进制 XML")
        val rootSize = minOf(xmlLe32(data, 4).toLong() and 0xFFFFFFFFL, data.size.toLong()).toInt()
        if (rootSize < 8) throw IllegalArgumentException("AndroidManifest 长度无效")
        var pos = 8
        while (pos + 8 <= rootSize) {
            val type = xmlLe16(data, pos)
            val headerSize = xmlLe16(data, pos + 2)
            val chunkSize = xmlLe32u(data, pos + 4)
            if (chunkSize < 8 || chunkSize > (rootSize - pos).toLong()) break
            val end = pos + chunkSize.toInt()
            when (type) {
                CHUNK_STRING_POOL -> if (headerSize >= 28) pool = parseStringPool(pos, headerSize, end)
                CHUNK_RESOURCE_MAP -> {
                    val count = ((end - (pos + headerSize)) / 4).coerceAtLeast(0)
                    resourceIds = IntArray(count) { xmlLe32(data, pos + headerSize + it * 4) }
                }
                CHUNK_START_ELEMENT -> if (headerSize >= 16) parseStartElement(pos, headerSize, end)
                CHUNK_END_ELEMENT -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            }
            pos = end
        }
        return ApkManifest(
            packageName = packageName.orEmpty(),
            versionCode = versionCode,
            versionName = versionName,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = permissions.toList(),
            label = label,
            icon = icon,
        )
    }

    private fun parseStringPool(chunkStart: Int, headerSize: Int, chunkEnd: Int): StringPool? {
        val count = xmlLe32(data, chunkStart + 8)
        val flags = xmlLe32(data, chunkStart + 16)
        val stringsStart = xmlLe32(data, chunkStart + 20)
        if (count < 0 || count > 1_000_000) return null
        val offsetsStart = chunkStart + headerSize
        val offsetsEnd = offsetsStart + count * 4
        if (offsetsEnd > chunkEnd) return null
        val dataStart = chunkStart + stringsStart
        if (dataStart < chunkStart || dataStart > chunkEnd) return null
        return StringPool(data, offsetsStart, count, dataStart, chunkEnd, (flags and 0x100) != 0)
    }

    private fun parseStartElement(chunkStart: Int, headerSize: Int, chunkEnd: Int) {
        val ext = chunkStart + headerSize
        if (ext + 20 > chunkEnd) return
        val nameIdx = xmlLe32(data, ext + 4)
        val attrStart = xmlLe16(data, ext + 8)
        val attrSize = xmlLe16(data, ext + 10)
        val attrCount = xmlLe16(data, ext + 12)
        val element = stringAt(nameIdx) ?: return
        val parent = stack.lastOrNull()
        val attrsStart = ext + attrStart
        val attrs = ArrayList<Attr>(attrCount.coerceAtMost(256))
        if (attrSize >= 20 && attrCount in 0..255) {
            for (i in 0 until attrCount) {
                val a = attrsStart + i * attrSize
                if (a + 20 > chunkEnd) break
                val nsIdx = xmlLe32(data, a)
                val attrNameIdx = xmlLe32(data, a + 4)
                val rawIdx = xmlLe32(data, a + 8)
                val dataType = data[a + 15].toInt() and 0xFF
                val dataVal = xmlLe32(data, a + 16)
                val attrName = stringAt(attrNameIdx) ?: ""
                val resId = resourceIds?.takeIf { attrNameIdx in it.indices }?.get(attrNameIdx)
                attrs += Attr(
                    namespace = if (nsIdx == NO_INDEX) null else stringAt(nsIdx),
                    name = attrName,
                    resId = resId,
                    raw = if (rawIdx == NO_INDEX) null else stringAt(rawIdx),
                    dataType = dataType,
                    data = dataVal,
                )
            }
        }
        when (element) {
            "manifest" -> {
                attrs.firstOrNull { it.name == "package" }?.stringValue(pool)?.let { packageName = it }
                attrs.firstOrNull { it.matches("versionCode", ATTR_VERSION_CODE) }?.intValue()?.let { versionCode = it }
                attrs.firstOrNull { it.matches("versionName", ATTR_VERSION_NAME) }?.stringValue(pool)?.let { versionName = it }
            }
            "uses-sdk" -> {
                attrs.firstOrNull { it.matches("minSdkVersion", ATTR_MIN_SDK) }?.intValue()?.let { minSdk = it.toInt() }
                attrs.firstOrNull { it.matches("targetSdkVersion", ATTR_TARGET_SDK) }?.intValue()?.let { targetSdk = it.toInt() }
            }
            "application" -> {
                attrs.firstOrNull { it.matches("label", ATTR_LABEL) }?.stringValue(pool)?.let { label = it }
                attrs.firstOrNull { it.matches("icon", ATTR_ICON) }?.stringValue(pool)?.let { icon = it }
            }
            "uses-permission", "uses-permission-sdk-23" -> if (parent == "manifest") {
                attrs.firstOrNull { it.matches("name", ATTR_NAME) }?.stringValue(pool)?.let { permissions += it }
            }
        }
        stack += element
    }

    private fun stringAt(index: Int): String? {
        if (index == -1) return null
        return pool?.get(index)
    }

    private data class Attr(
        val namespace: String?,
        val name: String,
        val resId: Int?,
        val raw: String?,
        val dataType: Int,
        val data: Int,
    ) {
        fun matches(expectedName: String, expectedResId: Int): Boolean =
            (name == expectedName && (namespace == null || namespace == "http://schemas.android.com/apk/res/android")) ||
                resId == expectedResId

        fun stringValue(pool: StringPool?): String? = when {
            raw != null -> raw
            dataType == TYPE_STRING -> pool?.get(data)
            else -> null
        }

        fun intValue(): Long? = when {
            dataType in TYPE_FIRST_INT..TYPE_LAST_INT -> data.toLong() and 0xFFFFFFFFL
            else -> null
        }
    }

    private class StringPool(
        private val data: ByteArray,
        private val offsetsStart: Int,
        private val count: Int,
        private val dataStart: Int,
        private val chunkEnd: Int,
        private val utf8: Boolean,
    ) {
        private val cache = HashMap<Int, String>()
        fun get(index: Int): String? {
            if (index < 0 || index >= count) return null
            cache[index]?.let { return it }
            val rel = xmlLe32u(data, offsetsStart + index * 4)
            if (rel < 0 || rel > (chunkEnd - dataStart)) return null
            val start = dataStart + rel.toInt()
            val decoded = runCatching {
                if (utf8) decodeUtf8(start) else decodeUtf16(start)
            }.getOrNull() ?: return null
            cache[index] = decoded
            return decoded
        }

        private fun decodeUtf8(start: Int): String? {
            var p = start
            if (p >= chunkEnd) return null
            val b0 = data[p].toInt() and 0xFF
            p += 1
            if (b0 and 0x80 != 0) {
                if (p >= chunkEnd) return null
                p += 1
            }
            if (p >= chunkEnd) return null
            val l0 = data[p].toInt() and 0xFF
            p += 1
            val byteLen = if (l0 and 0x80 != 0) {
                if (p >= chunkEnd) return null
                val l1 = data[p].toInt() and 0xFF
                p += 1
                ((l0 and 0x7F) shl 8) or l1
            } else l0
            if (byteLen < 0 || p + byteLen > chunkEnd) return null
            return String(data, p, byteLen, Charsets.UTF_8)
        }

        private fun decodeUtf16(start: Int): String? {
            var p = start
            if (p + 2 > chunkEnd) return null
            val first = xmlLe16(data, p)
            p += 2
            val len = if (first and 0x8000 != 0) {
                if (p + 2 > chunkEnd) return null
                val second = xmlLe16(data, p)
                p += 2
                ((first and 0x7FFF) shl 16) or second
            } else first
            if (len < 0 || p + len * 2 > chunkEnd) return null
            return String(data, p, len * 2, Charsets.UTF_16LE)
        }
    }

}

private fun xmlLe16(b: ByteArray, off: Int): Int =
    (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

private fun xmlLe32(b: ByteArray, off: Int): Int =
    (b[off].toInt() and 0xFF) or
        ((b[off + 1].toInt() and 0xFF) shl 8) or
        ((b[off + 2].toInt() and 0xFF) shl 16) or
        ((b[off + 3].toInt() and 0xFF) shl 24)

private fun xmlLe32u(b: ByteArray, off: Int): Long = xmlLe32(b, off).toLong() and 0xFFFFFFFFL