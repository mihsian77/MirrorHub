package io.github.mihsian77.mirrorhub

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 机器可读的下载凭证。
 * 字段名用下划线风格，方便非 Kotlin 工具直接解析；校验状态不写死在凭证里，
 * 由校验方拿本地文件和凭证里的 sha256 / expected_sha256 现算。
 */
@Serializable
data class DownloadReceipt(
    @SerialName("schema_version") val schemaVersion: String = CONTRACT_SCHEMA_VERSION,
    val title: String = "",
    val url: String = "",
    @SerialName("local_path") val localPath: String = "",
    val bytes: Long = 0,
    @SerialName("node_id") val nodeId: String? = null,
    val time: Long = 0,
    val sha256: String? = null,
    @SerialName("expected_sha256") val expectedSha256: String? = null,
    val route: List<String> = emptyList(),
    val status: String = "",
)

data class ReceiptCheck(
    val ok: Boolean,
    val reason: String,
    val actualSha256: String?,
    val actualBytes: Long,
)

object Receipts {
    private val format = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(receipt: DownloadReceipt): String = format.encodeToString(DownloadReceipt.serializer(), receipt)

    fun parse(text: String): DownloadReceipt = format.decodeFromString(DownloadReceipt.serializer(), text)

    /** 校验本地文件是否与凭证一致；任何一项对不上都给出机器可读的 reason。 */
    fun verify(receipt: DownloadReceipt, file: File = File(receipt.localPath)): ReceiptCheck {
        if (!file.isFile) return ReceiptCheck(false, "missing_file", null, 0)
        val actualBytes = file.length()
        if (receipt.bytes > 0 && actualBytes != receipt.bytes) {
            return ReceiptCheck(false, "size_mismatch", FileHash.sha256(file), actualBytes)
        }
        val actualSha = FileHash.sha256(file)
        val recorded = FileHash.normalizeSha256(receipt.sha256)
            ?: return ReceiptCheck(false, "receipt_no_sha256", actualSha, actualBytes)
        if (!actualSha.equals(recorded, ignoreCase = true)) {
            return ReceiptCheck(false, "sha256_mismatch", actualSha, actualBytes)
        }
        val expected = FileHash.normalizeSha256(receipt.expectedSha256)
        if (expected != null && !actualSha.equals(expected, ignoreCase = true)) {
            return ReceiptCheck(false, "digest_mismatch", actualSha, actualBytes)
        }
        return ReceiptCheck(true, "ok", actualSha, actualBytes)
    }

    fun message(reason: String): String = when (reason) {
        "ok" -> "文件与凭证一致"
        "missing_file" -> "本地文件不存在"
        "size_mismatch" -> "文件大小与凭证不一致"
        "receipt_no_sha256" -> "凭证里没有有效的 SHA-256，无法校验"
        "sha256_mismatch" -> "文件 SHA-256 与凭证不一致"
        "digest_mismatch" -> "文件与 GitHub 发布摘要不一致"
        else -> reason
    }
}