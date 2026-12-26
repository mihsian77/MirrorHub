package com.mirrorhub.android

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PartChunk(
    val start: Long = 0L,
    val end: Long = 0L,
    val done: Long = 0L,
)

/** .part 旁路元数据：续传前核对来源、发布摘要、总大小与 ETag，避免同名文件跨版本混拼。 */
@Serializable
data class PartMeta(
    val url: String = "",
    @SerialName("expected_sha256") val expectedSha256: String? = null,
    @SerialName("total_bytes") val totalBytes: Long? = null,
    val etag: String? = null,
    /** 多连接预分配 .part 时记录每段已写入字节数；空列表表示单流片段，进度看文件长度 */
    val chunks: List<PartChunk> = emptyList(),
)

/**
 * 下载落盘的文件名规则。
 *
 * 半成品一律写 `<目标名>.part`，只在下载完整后才改名成正式文件：
 * 同名旧文件（比如各版本都叫 app-debug.apk）不会被 Range 续传当成同一份内容，拼接出坏包。
 */
object DownloadFiles {

    private const val MAX_NAME = 120
    private val metaJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** 拿掉路径分隔符和控制字符，防止资产名把文件写出下载目录 */
    fun sanitize(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.map { ch -> if (ch.code < 32 || ch == ':' || ch == '*' || ch == '?' || ch == '"' || ch == '<' || ch == '>' || ch == '|') '_' else ch }
            .joinToString("")
            .trim()
            .trimStart('.')
        val name = cleaned.ifBlank { "download" }
        if (name.length <= MAX_NAME) return name
        // 截断时保住扩展名，否则系统安装器/打开方式会因后缀丢失拒绝文件
        val dot = name.lastIndexOf('.')
        if (dot > 0 && dot < name.length - 1) {
            val ext = name.substring(dot)
            if (ext.length <= 24) {
                val keep = MAX_NAME - ext.length
                if (keep > 0) return name.substring(0, keep).trimEnd() + ext
            }
        }
        return name.take(MAX_NAME)
    }

    /** 正式文件名：目录里已经有同名文件就加 (1)、(2)，不覆盖旧下载；reserved 是队列里预留的名字 */
    fun targetFile(dir: File, name: String, reserved: Set<String> = emptySet()): File {
        fun free(candidate: File) = !candidate.exists() && candidate.name !in reserved
        val first = File(dir, name)
        if (free(first)) return first
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            val candidate = File(dir, "$stem ($i)$ext")
            if (free(candidate)) return candidate
            i++
        }
    }

    /** 半成品文件跟目标名绑定，取消后重下同一目标还能续传 */
    fun partFile(target: File): File = File(target.parentFile, "${target.name}.part")

    /** .part 旁边的元数据文件，跟 .part 同名加 .meta 后缀 */
    fun metaFile(part: File): File = File(part.parentFile, "${part.name}.meta")

    /** 队列落盘时可能出现的全部临时文件后缀，正式文件列表与清理都靠它区分 */
    fun isSidecarName(name: String): Boolean =
        name.endsWith(".part") || name.endsWith(".part.meta") || name.endsWith(".part.meta.tmp")

    /** 某个目标会占用的临时文件名集合，清理孤儿片段时用来判断是否仍被队列引用 */
    fun sidecarNames(target: File): Set<String> {
        val part = partFile(target)
        val meta = metaFile(part)
        return setOf(part.name, meta.name, "${meta.name}.tmp")
    }

    /**
     * 找下载目录里没被当前队列引用的临时片段。队列里任一任务（含暂停、等待 Wi-Fi、排队）
     * 的 targetPath 都会保护它的 .part/.meta/.meta.tmp；已完成文件不在清理范围内。
     */
    fun orphanSidecars(dir: File, queueTargets: Collection<File>): List<File> {
        val referenced = queueTargets.flatMap { sidecarNames(it) }.toSet()
        return dir.listFiles()
            ?.filter { it.isFile && isSidecarName(it.name) && it.name !in referenced }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    fun readMeta(part: File): PartMeta? = runCatching {
        val f = metaFile(part)
        if (!f.isFile) return@runCatching null
        metaJson.decodeFromString(PartMeta.serializer(), f.readText())
    }.getOrNull()

    /** 写元数据；目录不可写、磁盘满或重命名失败都返回 false，调用方不能当成功。 */
    fun writeMeta(part: File, meta: PartMeta): Boolean = runCatching {
        val f = metaFile(part)
        if (!f.parentFile.isDirectory && !f.parentFile.mkdirs() && !f.parentFile.isDirectory) return@runCatching false
        val tmp = File(f.parentFile, "${f.name}.tmp")
        if (tmp.exists()) tmp.delete()
        tmp.writeText(metaJson.encodeToString(PartMeta.serializer(), meta))
        if (f.exists()) f.delete()
        val ok = tmp.renameTo(f)
        if (!ok) tmp.delete()
        ok
    }.getOrDefault(false)

    /** 删掉半成品和它的元数据，校验不过、分块失败或用户移出暂停队列时用 */
    fun discardPart(part: File) {
        part.delete()
        metaFile(part).delete()
    }

    /** 多连接分段进度必须首尾相接覆盖整个文件，且每段 done 不超过段长。 */
    fun isChunkLayoutValid(meta: PartMeta, totalBytes: Long?): Boolean {
        val total = totalBytes?.takeIf { it > 0 } ?: return false
        if (meta.chunks.isEmpty()) return false
        var cursor = 0L
        for (chunk in meta.chunks) {
            if (chunk.start != cursor || chunk.end < chunk.start) return false
            val length = chunk.end - chunk.start + 1
            if (chunk.done < 0 || chunk.done > length) return false
            cursor = chunk.end + 1
        }
        return cursor == total
    }

    /** 只有预分配长度与总大小一致、分段布局完整时才认这份分块进度。 */
    fun validChunkMeta(part: File): PartMeta? {
        if (!part.isFile) return null
        val meta = readMeta(part) ?: return null
        val total = meta.totalBytes ?: return null
        if (part.length() != total || !isChunkLayoutValid(meta, total)) return null
        return meta
    }

    /** 当前 .part 真正已经写下的字节数：单流看文件长度，多连接看分段 done 之和。 */
    fun resumableBytes(part: File): Long {
        if (!part.isFile) return 0L
        val meta = readMeta(part) ?: return part.length()
        if (meta.chunks.isEmpty()) return part.length()
        val valid = validChunkMeta(part) ?: return 0L
        return valid.chunks.sumOf { it.done }
    }

    /** 保存多连接每段已写入字节数；元数据已被删除或还没建好时返回 false。 */
    fun saveChunks(part: File, chunks: List<PartChunk>): Boolean {
        val meta = readMeta(part) ?: return false
        return writeMeta(part, meta.copy(chunks = chunks))
    }

    fun isCompatible(part: File, url: String, expectedSha256: String?): Boolean {
        if (!part.isFile) return false
        val meta = readMeta(part) ?: return false
        if (meta.url != DirectLink.bindingKey(url)) return false
        val metaSha = FileHash.normalizeSha256(meta.expectedSha256)
        val wantSha = FileHash.normalizeSha256(expectedSha256)
        if (metaSha != wantSha) return false
        val total = meta.totalBytes
        if (total != null && total > 0 && part.length() > total) return false
        return true
    }

    /**
     * 准备续传：已有 .part 必须来源、摘要一致且没超过总大小，否则删掉重下；
     * 无论能否续传都先写一份基础元数据，后续响应会补全 total/etag。
     */
    fun preparePart(part: File, url: String, expectedSha256: String?): Boolean {
        val digest = FileHash.normalizeSha256(expectedSha256)
        val resume = isCompatible(part, url, digest)
        if (!resume) discardPart(part)
        val old = if (resume) readMeta(part) else null
        writeMeta(part, (old ?: PartMeta()).copy(url = DirectLink.bindingKey(url), expectedSha256 = digest))
        return resume
    }

    /** 响应头回来之后补全总大小和 ETag；replace=true 用于 200/从 0 开始的新响应，清掉旧版本记录 */
    fun recordResponse(part: File, totalBytes: Long?, etag: String?, replace: Boolean = false): Boolean {
        val meta = readMeta(part) ?: return false
        val nextTotal = if (replace) totalBytes?.takeIf { it > 0 } else totalBytes?.takeIf { it > 0 } ?: meta.totalBytes
        val nextEtag = if (replace) etag?.takeIf { it.isNotBlank() } else etag?.takeIf { it.isNotBlank() } ?: meta.etag
        if (!replace && nextTotal == meta.totalBytes && nextEtag == meta.etag) return true
        return writeMeta(part, meta.copy(totalBytes = nextTotal, etag = nextEtag))
    }

    /** 追加续传前核对响应：总大小或 ETag 与 .part 记录不一致就不能拼 */
    fun canAppend(part: File, totalBytes: Long?, etag: String?): Boolean {
        if (!part.isFile) return false
        val meta = readMeta(part) ?: return false
        val existing = part.length()
        if (totalBytes != null && totalBytes > 0 && existing >= totalBytes) return false
        val oldTotal = meta.totalBytes
        if (oldTotal != null && oldTotal > 0 && totalBytes != null && totalBytes > 0 && oldTotal != totalBytes) return false
        val oldEtag = meta.etag?.takeIf { it.isNotBlank() }
        val newEtag = etag?.takeIf { it.isNotBlank() }
        if (oldEtag != null && newEtag != null && oldEtag != newEtag) return false
        return recordResponse(part, totalBytes, newEtag)
    }

    /** 下完改名；renameTo 在同目录下是原子的，失败才退回复制；复制失败清理目标，不留下半截正式文件 */
    fun finish(part: File, target: File): Boolean {
        if (!part.exists()) return false
        val ok = if (part.renameTo(target)) true else runCatching {
            part.copyTo(target, overwrite = true)
            part.delete()
            target.exists()
        }.getOrDefault(false)
        if (ok) metaFile(part).delete()
        else if (part.exists()) target.delete()
        return ok
    }
}