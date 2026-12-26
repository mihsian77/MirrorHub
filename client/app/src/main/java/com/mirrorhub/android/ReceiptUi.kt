package com.mirrorhub.android

/** 机器可读的凭证。状态字段只描述下载当时的结论，校验方应重新对照文件现算 SHA-256。 */
fun HistoryRow.toReceipt(): DownloadReceipt = DownloadReceipt(
    schemaVersion = CONTRACT_SCHEMA_VERSION,
    title = title,
    url = if (runCatching { GitHubUrl.parse(url).kind }.getOrNull() == GitHubUrl.Kind.DIRECT) DirectLink.receiptUrl(url) else url,
    localPath = file,
    bytes = bytes,
    nodeId = nodeId,
    time = at,
    sha256 = sha256,
    expectedSha256 = expectedSha256,
    route = route,
    status = when {
        !ok -> "failed"
        sha256.isNullOrBlank() -> "unverified"
        expectedSha256.isNullOrBlank() -> "hash_only"
        sha256.equals(expectedSha256, ignoreCase = true) -> "verified_digest"
        else -> "digest_mismatch"
    },
)

fun HistoryRow.receiptJson(): String = Receipts.encode(toReceipt())