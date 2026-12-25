package com.mirrorhub.android

/** 本机测速结论：延迟必测，吞吐与异常原因可选；排序用这几项 */
data class ProbeRank(
    val ok: Boolean?,
    val latencyMs: Int?,
    val speedBytesPerSec: Long? = null,
    /** 延迟通过但吞吐/分段样本异常时的原因，用来把“能通但分段坏”的节点往后放 */
    val speedError: String? = null,
)

/**
 * 综合分（毫秒）：延迟 + 半份 512 KB 吞吐耗时。
 * 没有速度时退化成延迟本身，和旧的纯延迟排序保持一致。
 */
fun probeScore(rank: ProbeRank): Long {
    val latency = (rank.latencyMs ?: Int.MAX_VALUE).toLong()
    val speed = rank.speedBytesPerSec
    val transfer = if (speed != null && speed > 0) {
        (Prober.SPEED_BYTES.toLong() * 1000L / speed) / 2L
    } else 0L
    return latency + transfer
}

/**
 * 下载候选排序：
 * - 本机测过且通、吞吐正常的排最前，按综合推荐分（延迟 + 吞吐）从快到慢
 * - 本机通了但仅支持单流（speed_bad_status）与未测节点同档；未测保持快照顺序
 * - 伪 Range 等吞吐异常、服务端 range_ok=false 的排在未测节点之后
 * - 本机测速失败的沉底，前面都没成时再试它
 * 返回的候选把 latencyMs 换成实测值（没测过或失败为 null），服务端 range 字段原样保留。
 */
fun rankCandidatesForDownload(
    candidates: List<Candidate>,
    local: Map<String, ProbeRank>,
): List<Candidate> {
    fun tier(c: Candidate): Int {
        val r = local[c.id]
        if (r?.ok == false) return 3
        if (r?.ok == true && r.latencyMs != null) {
            return when {
                r.speedError == null && c.rangeOk != false -> 0
                (r.speedError == null || r.speedError == "speed_bad_status") && c.rangeOk != false -> 1
                else -> 2
            }
        }
        return if (c.rangeOk == false) 2 else 1
    }
    val ordered = candidates.sortedWith(
        compareBy<Candidate> { tier(it) }
            .thenBy { c ->
                local[c.id]?.takeIf { it.ok == true }?.let { probeScore(it) } ?: Long.MAX_VALUE
            }
    )
    return ordered.map { c ->
        val r = local[c.id]
        if (r?.ok == true) c.copy(latencyMs = r.latencyMs) else c.copy(latencyMs = null)
    }
}