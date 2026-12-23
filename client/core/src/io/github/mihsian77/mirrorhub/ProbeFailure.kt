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
        error == "SocketException" -> "网络连接中断"
        error == "EOFException" -> "连接提前断开"
        error == "InterruptedIOException" -> "读取超时或被中断"
        error == "MalformedURLException" -> "节点地址格式不对"
        error == "ProtocolException" -> "节点不支持这个请求方式"
        error == "speed_sample_short" -> "测速样本不足，速度未计入"
        error == "speed_sample_empty" -> "测速样本为空，速度未计入"
        error == "speed_bad_status" -> "测速响应不是 206，速度未计入"
        error == "bad_content_range" -> "测速响应范围不对，速度未计入"
        error == "build_failed" -> "节点模板拼不出测速地址"
        error.startsWith("HTTP 401") || error.startsWith("HTTP 403") ->
            "$error：节点拒绝访问，多半不代理这个地址"
        error.startsWith("HTTP 429") -> "HTTP 429：节点限流"
        error.startsWith("HTTP 5") -> "$error：节点或上游报错"
        error.endsWith("Exception") -> "网络异常，没拿到结果"
        else -> error
    }
}
