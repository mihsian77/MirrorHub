package com.mirrorhub.android

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun runApkInspectorTests() {
    val manifest = AxmlFixture()
        .start(
            "manifest",
            listOf(
                AxmlFixture.Attr.string("package", "com.example.demo", androidNs = false),
                AxmlFixture.Attr.int("versionCode", 7),
                AxmlFixture.Attr.string("versionName", "1.2.3"),
            ),
        )
        .start(
            "uses-sdk",
            listOf(
                AxmlFixture.Attr.int("minSdkVersion", 24),
                AxmlFixture.Attr.int("targetSdkVersion", 34),
            ),
        )
        .end("uses-sdk")
        .start("uses-permission", listOf(AxmlFixture.Attr.string("name", "android.permission.INTERNET")))
        .end("uses-permission")
        .start(
            "application",
            listOf(AxmlFixture.Attr.string("label", "Demo App")),
        )
        .end("application")
        .start("uses-permission", listOf(AxmlFixture.Attr.string("name", "android.permission.POST_NOTIFICATIONS")))
        .end("uses-permission")
        .end("manifest")
        .build()

    val parsed = ApkInspector.parseManifest(manifest)
    eq("apk.manifest.package", "com.example.demo", parsed.packageName)
    eq("apk.manifest.vc", 7L, parsed.versionCode)
    eq("apk.manifest.vn", "1.2.3", parsed.versionName)
    eq("apk.manifest.min", 24, parsed.minSdk)
    eq("apk.manifest.target", 34, parsed.targetSdk)
    eq("apk.manifest.label", "Demo App", parsed.label)
    eq(
        "apk.manifest.perms",
        listOf("android.permission.INTERNET", "android.permission.POST_NOTIFICATIONS"),
        parsed.permissions,
    )

    // 从临时 APK 走完整 ZIP 读取，检查原生库目录识别
    val tmp = File.createTempFile("apk-inspector-", ".apk")
    try {
        ZipOutputStream(FileOutputStream(tmp)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(manifest)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("lib/arm64-v8a/libdemo.so"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("lib/x86_64/libdemo.so"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
        }
        val result = ApkInspector.inspect(tmp)
        check("apk.inspect.ok", result.info != null && result.error == null, result.toString())
        eq("apk.inspect.pkg", "com.example.demo", result.info?.packageName)
        eq("apk.inspect.abis", listOf("arm64-v8a", "x86_64"), result.info?.nativeAbis)
        check("apk.inspect.signer.none", result.info?.signerSha256 == null && result.info?.signerCount == 0)
        val summary = ApkInspector.summary(result.info!!)
        check("apk.summary.pkg", summary.contains("com.example.demo") && summary.contains("1.2.3"), summary)
        check("apk.summary.perm", summary.contains("权限：2 项"), summary)
    } finally {
        tmp.delete()
    }

    // 损坏的 AndroidManifest 不能把解析器带崩
    val bad = File.createTempFile("apk-inspector-bad-", ".apk")
    try {
        ZipOutputStream(FileOutputStream(bad)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(byteArrayOf(3, 0, 8, 0, 16, 0, 0, 0, 1, 2, 3, 4))
            zip.closeEntry()
        }
        val result = ApkInspector.inspect(bad)
        check("apk.bad.rejected", result.info == null && result.error != null, result.toString())
    } finally {
        bad.delete()
    }

    val notApk = File.createTempFile("apk-inspector-", ".txt")
    try {
        notApk.writeText("not an apk")
        eq("apk.not.apk", "不是 APK 文件", ApkInspector.inspect(notApk).error)
    } finally {
        notApk.delete()
    }
    eq("apk.missing", "文件不存在", ApkInspector.inspect(File("/no/such/file.apk")).error)

    // 本地已有构建产物时顺便对照真实 APK；CI 没编 App 时跳过，不影响单测。
    val real = File("app/build/outputs/apk/debug/app-debug.apk")
    if (real.isFile) {
        val result = ApkInspector.inspect(real)
        val info = result.info
        check("apk.real.ok", info != null && result.error == null, result.toString())
        if (info != null) {
            eq("apk.real.pkg", "com.mirrorhub.android", info.packageName)
            check("apk.real.signer", info.signerSha256?.length == 64 && info.signerCount == 1, info.signerSha256 ?: "")
            check("apk.real.scheme", info.signatureSchemes.contains("v2"), info.signatureSchemes.toString())
        }
    }
}

/** 在测试里拼一个最小 Android 二进制 XML，验证 AXML 解析路径而不依赖构建产物。 */
private class AxmlFixture {
    data class Attr(
        val name: String,
        val namespace: String?,
        val raw: String?,
        val dataType: Int,
        val data: Any,
    ) {
        companion object {
            const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
            fun string(name: String, value: String, androidNs: Boolean = true) =
                Attr(name, if (androidNs) ANDROID_NS else null, value, TYPE_STRING, value)
            fun int(name: String, value: Int) = Attr(name, ANDROID_NS, null, TYPE_INT_DEC, value)
        }
    }

    private data class Event(val start: Boolean, val name: String, val attrs: List<Attr> = emptyList())

    private val strings = LinkedHashMap<String, Int>()
    private val events = mutableListOf<Event>()

    fun start(name: String, attrs: List<Attr> = emptyList()): AxmlFixture {
        events += Event(true, name, attrs)
        return this
    }

    fun end(name: String): AxmlFixture {
        events += Event(false, name)
        return this
    }

    private fun s(value: String): Int = strings.getOrPut(value) { strings.size }

    fun build(): ByteArray {
        // 先登记字符串，保证所有索引在写出字符串池前固定
        events.forEach { event ->
            s(event.name)
            event.attrs.forEach { attr ->
                s(attr.name)
                attr.namespace?.let { s(it) }
                attr.raw?.let { s(it) }
                if (attr.dataType == TYPE_STRING) s(attr.data.toString())
            }
        }
        val pool = buildStringPool()
        val body = ByteArrayOutputStream()
        body.write(pool)
        events.forEach { event ->
            if (event.start) {
                body.write(startElement(event.name, event.attrs))
            } else {
                body.write(endElement(event.name))
            }
        }
        val out = ByteArrayOutputStream()
        out.writeLe16(0x0003)
        out.writeLe16(8)
        out.writeLe32(8 + body.size())
        out.write(body.toByteArray())
        return out.toByteArray()
    }

    private fun buildStringPool(): ByteArray {
        val data = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        strings.keys.forEachIndexed { index, value ->
            offsets[index] = data.size()
            val bytes = value.toByteArray(Charsets.UTF_8)
            data.write(value.length)
            data.write(bytes.size)
            data.write(bytes)
            data.write(0)
        }
        while (data.size() % 4 != 0) data.write(0)
        val dataBytes = data.toByteArray()
        val chunkSize = 28 + offsets.size * 4 + dataBytes.size
        val out = ByteArrayOutputStream()
        out.writeLe16(0x0001)
        out.writeLe16(28)
        out.writeLe32(chunkSize)
        out.writeLe32(strings.size)
        out.writeLe32(0)
        out.writeLe32(0x100) // UTF-8
        out.writeLe32(28 + offsets.size * 4) // stringsStart，相对 chunk 起始，紧跟偏移表
        out.writeLe32(0)
        offsets.forEach { out.writeLe32(it) }
        out.write(dataBytes)
        return out.toByteArray()
    }

    private fun startElement(name: String, attrs: List<Attr>): ByteArray {
        val out = ByteArrayOutputStream()
        out.writeLe16(0x0102)
        out.writeLe16(16)
        out.writeLe32(16 + 20 + attrs.size * 20)
        out.writeLe32(0)
        out.writeLe32(0xFFFFFFFF.toInt())
        out.writeLe32(0xFFFFFFFF.toInt())
        out.writeLe32(s(name))
        out.writeLe16(20)
        out.writeLe16(20)
        out.writeLe16(attrs.size)
        out.writeLe16(0)
        out.writeLe16(0)
        out.writeLe16(0)
        attrs.forEach { attr ->
            out.writeLe32(attr.namespace?.let { s(it) } ?: 0xFFFFFFFF.toInt())
            out.writeLe32(s(attr.name))
            out.writeLe32(attr.raw?.let { s(it) } ?: 0xFFFFFFFF.toInt())
            out.writeLe16(8)
            out.write(0)
            out.write(attr.dataType)
            when (attr.dataType) {
                TYPE_STRING -> out.writeLe32(s(attr.data.toString()))
                else -> out.writeLe32(attr.data as Int)
            }
        }
        return out.toByteArray()
    }

    private fun endElement(name: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.writeLe16(0x0103)
        out.writeLe16(16)
        out.writeLe32(24)
        out.writeLe32(0)
        out.writeLe32(0xFFFFFFFF.toInt())
        out.writeLe32(0xFFFFFFFF.toInt())
        out.writeLe32(s(name))
        return out.toByteArray()
    }

    companion object {
        const val TYPE_STRING = 0x03
        const val TYPE_INT_DEC = 0x10
    }
}

private fun ByteArrayOutputStream.writeLe16(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
}

private fun ByteArrayOutputStream.writeLe32(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 24) and 0xFF)
}