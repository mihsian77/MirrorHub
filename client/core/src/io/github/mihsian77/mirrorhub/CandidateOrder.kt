package io.github.mihsian77.mirrorhub

/** 本机测速结论，排序只用这两项 */
data class ProbeRank(val ok: Boolean?, val latencyMs: Int?)

/**
 * 下载候选排序：
 * - 本机测过且通的排前面，按实测延迟从快到慢（和节点页的排行一致）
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
        }.thenBy { c -> local[c.id]?.takeIf { it.ok == true }?.latencyMs ?: Int.MAX_VALUE }
    )
    return ordered.map { c ->
        val r = local[c.id]
        if (r?.ok == true) c.copy(latencyMs = r.latencyMs) else c.copy(latencyMs = null)
    }
}
