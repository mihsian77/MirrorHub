package com.mirrorhub.android

/**
 * 下载失败的原始串是「节点id: 异常类 消息」，直接甩给用户没法看。
 * 这里剥掉节点前缀和异常类名、翻成人话，再把试过几个节点带上。
 */
object DownloadFailure {

    /** GitHub 直连兜底在下载路线里的固定节点 id */
    const val DIRECT_NODE_ID = "direct"

    /** 非 GitHub 直链直连源站的固定节点 id */
    const val SOURCE_DIRECT_NODE_ID = "source_direct"

    private val EXCEPTION = Regex("^([A-Za-z]*Exception)\\s*(.*)$")

    fun label(error: String?, nodesTried: Int = 0): String {
        val raw = error.orEmpty()
        if (raw.isBlank()) return "未知原因"
        val reason = reasonOf(raw)
        val where = if (nodesTried > 1) "试了 $nodesTried 个节点：" else ""
        return where + reason
    }

    /** 节点 id 的展示名：GitHub 直连兜底与直链源站分开显示。 */
    fun nodeDisplayName(nodeId: String?): String = when {
        nodeId.isNullOrBlank() -> "直连"
        nodeId == DIRECT_NODE_ID -> "直连 GitHub"
        nodeId == SOURCE_DIRECT_NODE_ID -> "直连源站"
        else -> nodeId
    }

    fun isDirectNode(nodeId: String?): Boolean =
        nodeId == DIRECT_NODE_ID || nodeId == SOURCE_DIRECT_NODE_ID

    fun isSourceDirect(nodeId: String?): Boolean = nodeId == SOURCE_DIRECT_NODE_ID

    /** 下载路线用：保留节点名，把错误翻译成人话。 */
    fun routeLabel(error: String): String {
        val raw = error.trim()
        val node = if (raw.contains(": ")) raw.substringBefore(": ").trim() else ""
        val reason = label(raw)
        return if (node.isNotBlank()) "${nodeDisplayName(node)}：$reason" else reason
    }

    /**
     * 多个节点的失败原因汇总：按原因归类，出现最多的排前面。
     * errors 为空时退回 label(fallback, nodesTried)，兼容「没有可用节点」这类没进循环就失败的情况。
     */
    fun summary(errors: List<String>, nodesTried: Int = 0, fallback: String? = null): String {
        if (errors.isEmpty()) return label(fallback, nodesTried)
        val groups = LinkedHashMap<String, Int>()
        for (e in errors) {
            val r = reasonOf(e)
            groups[r] = (groups[r] ?: 0) + 1
        }
        val ordered = groups.entries.sortedByDescending { it.value }
        val where = if (nodesTried > 1) "试了 $nodesTried 个节点：" else ""
        if (ordered.size == 1) return where + ordered[0].key
        return where + ordered.joinToString("；") { "${it.value} 个 ${it.key}" }
    }

    /** 把一条「节点id: 异常 消息」翻成人话，不带「试了 N 个节点」前缀 */
    private fun reasonOf(error: String): String {
        val raw = error
        val node = if (raw.contains(": ")) raw.substringBefore(": ").trim() else ""
        val tail = if (raw.contains(": ")) raw.substringAfter(": ") else raw
        val matched = EXCEPTION.find(tail)
        val cls = matched?.groupValues?.get(1).orEmpty()
        val rest = (matched?.groupValues?.get(2) ?: tail).trim()

        val directContext = node == SOURCE_DIRECT_NODE_ID || node.isEmpty()
        val reason = when {
            directContext && DirectFailure.isCode(rest) -> DirectFailure.message(rest)
            rest.startsWith("HTTP 404") -> "镜像上没有这个文件（404）"
            rest.startsWith("HTTP 401") || rest.startsWith("HTTP 403") -> "节点拒绝访问（${code(rest)}），多半不代理这个地址"
            rest.startsWith("HTTP 429") -> "节点限流（429），过一会儿再试"
            rest.startsWith("HTTP 5") -> "节点或上游出错（${code(rest)}）"
            rest.startsWith("HTTP ") -> "节点返回 ${code(rest)}"
            rest == "range_not_satisfiable" -> "断点续传对不上，重下也没成"
            rest == "bad_content_range" -> "节点返回的分段范围或文件大小不对"
            rest == "partial_content_range" -> "节点只返回了部分分段内容"
            rest == "size_mismatch" -> "传输长度不完整，重试可续传"
            rest == "sha256_mismatch" -> "文件校验没过（SHA-256 与发布摘要不一致）"
            cls == "SocketTimeoutException" -> "超时，节点没响应"
            cls == "UnknownHostException" -> "域名解析失败，检查网络"
            cls == "SSLHandshakeException" -> "TLS 握手失败"
            cls == "ConnectException" -> "连接被拒绝"
            cls == "NoRouteToHostException" -> "网络不可达"
            cls == "IOException" -> "传输中断，可以重试续传"
            rest == "没有可用节点" -> "没有可用节点"
            rest.isNotBlank() -> rest
            else -> tail
        }
        return reason
    }

    /** 从 "HTTP 502" 这类串里取出状态码，取不到就把原串带回去 */
    private fun code(text: String): String =
        text.substringAfter("HTTP ", "").substringBefore(" ").ifBlank { text }
}
