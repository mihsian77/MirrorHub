package io.github.mihsian77.mirrorhub

/** 测速失败原因翻成人话，别把异常类名直接甩给用户 */
object ProbeFailure {

    fun label(error: String?): String = when {
        error.isNullOrBlank() -> ""
        error == "content_mismatch" -> "返回内容不对：节点改写或限流"
        error == "SocketTimeoutException" -> "连接超时"
        error == "UnknownHostException" -> "域名解析失败"
        error == "SSLHandshakeException" -> "TLS 握手失败"
        error == "NoRouteToHostException" -> "网络不可达"
        error == "ConnectException" -> "连接被拒绝"
        error.startsWith("HTTP 401") || error.startsWith("HTTP 403") ->
            "$error：节点拒绝访问，多半不代理这个地址"
        error.startsWith("HTTP 429") -> "HTTP 429：节点限流"
        error.startsWith("HTTP 5") -> "$error：节点或上游报错"
        else -> error
    }
}
