package com.mirrorhub.android

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 当前节点清单与下载凭证共用的数据契约版本；不兼容改动才升。 */
const val CONTRACT_SCHEMA_VERSION = "1"

/** 解析失败时不要因为上游多一个字段就整个崩掉 */
val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
data class BootstrapNode(
    val id: String = "",
    val url: String = "",
    @SerialName("url_template") val urlTemplate: String? = null,
    @SerialName("latency_ms") val latencyMs: Int? = null,
)

@Serializable
data class Bootstrap(
    @SerialName("schema_version") val schemaVersion: String = CONTRACT_SCHEMA_VERSION,
    val source: String = "",
    val count: Int = 0,
    @SerialName("fetch_path") val fetchPath: String = "",
    @SerialName("freshness_hours") val freshnessHours: Int = 14,
    @SerialName("updated_at") val updatedAt: String = "",
    val nodes: List<BootstrapNode> = emptyList(),
)

@Serializable
data class MirrorNode(
    val id: String = "",
    val url: String = "",
    val domain: String = "",
    val category: String = "",
    @SerialName("latency_ms") val latencyMs: Int? = null,
    @SerialName("bandwidth_mbps") val bandwidthMbps: Double? = null,
    val capabilities: List<String> = emptyList(),
    @SerialName("url_template") val urlTemplate: String? = null,
    val apex: String = "",
    @SerialName("range_ok") val rangeOk: Boolean? = null,
    @SerialName("range_error") val rangeError: String? = null,
    @SerialName("release_range_ok") val releaseRangeOk: Boolean? = null,
    @SerialName("release_range_error") val releaseRangeError: String? = null,
)

@Serializable
data class Mirrors(
    @SerialName("schema_version") val schemaVersion: String = CONTRACT_SCHEMA_VERSION,
    val source: String = "",
    val count: Int = 0,
    @SerialName("freshness_hours") val freshnessHours: Int = 14,
    @SerialName("updated_at") val updatedAt: String = "",
    val nodes: List<MirrorNode> = emptyList(),
)

/** 一个待测/待用的节点，bootstrap 和 mirrors 都能折成这个形状 */
data class Candidate(
    val id: String,
    val url: String,
    val urlTemplate: String? = null,
    val latencyMs: Int? = null,
    val capabilities: List<String> = emptyList(),
    val apex: String = "",
    val rangeOk: Boolean? = null,
    val rangeError: String? = null,
    val releaseRangeOk: Boolean? = null,
    val releaseRangeError: String? = null,
)

fun Bootstrap.toCandidates(): List<Candidate> =
    nodes.map { Candidate(it.id, it.url, it.urlTemplate, it.latencyMs, listOf("raw")) }

fun Mirrors.toCandidates(): List<Candidate> =
    nodes.map {
        Candidate(
            it.id, it.url, it.urlTemplate, it.latencyMs, it.capabilities,
            apex = it.apex, rangeOk = it.rangeOk, rangeError = it.rangeError,
            releaseRangeOk = it.releaseRangeOk, releaseRangeError = it.releaseRangeError,
        )
    }
