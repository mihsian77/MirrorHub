package io.github.mihsian77.mirrorhub

/** bootstrap 的解析与排序：客户端在没有网络时读内置快照，有网时读 GitHub 上的那份 */
object BootstrapLoader {

    fun parse(text: String): Bootstrap = json.decodeFromString(text)

    /** 探测顺序按延迟升序，缺延迟的排最后，不猜 */
    fun probeOrder(nodes: List<BootstrapNode>): List<BootstrapNode> =
        nodes.sortedWith(compareBy({ it.latencyMs ?: Int.MAX_VALUE }, { it.id }))

    /** 拿 bootstrap 时优先用本地快照里的 fetch_path，快照丢了才回落到默认地址 */
    fun fetchUrls(bootstrap: Bootstrap?, defaultFetchPath: String): List<String> =
        listOfNotNull(
            bootstrap?.fetchPath?.takeIf { it.isNotBlank() },
            defaultFetchPath,
        ).distinct()
}
