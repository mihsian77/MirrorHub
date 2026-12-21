package io.github.mihsian77.mirrorhub

/** 本机测速结论：延迟必测，吞吐可选；排序只用这三项 */
data class ProbeRank(
    val ok: Boolean?,
    val latencyMs: Int?,
    val speedBytesPerSec: Long? = null,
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
 * - 本机测过且通的排前面，按综合推荐分（延迟 + 吞吐）从快到慢
 * - 没测过的保持原顺序，排在测过的后面，不拿服务端的旧延迟冒充本地测速
 * - 本机测速失败的沉底，前面都没成时再试它
 * 返回的候选把 latencyMs 换成实测值（没测过或失败为 null）。
 */
fun rankCandidatesForDownload(
    candidates: List<Candidate>,
    local: Map<String, ProbeRank>,
): List<Candidate> {
    val ordered = candidates.sortedWith(
        compareBy<Candidate> { c ->
            val r = local[c.id]
            when {
                r?.ok == true && r.latencyMs != null -> 0
                r?.ok == false -> 2
                else -> 1
            }
        }.thenBy { c ->
            local[c.id]?.takeIf { it.ok == true }?.let { probeScore(it) } ?: Long.MAX_VALUE
        }
    )
    return ordered.map { c ->
        val r = local[c.id]
        if (r?.ok == true) c.copy(latencyMs = r.latencyMs) else c.copy(latencyMs = null)
    }
}