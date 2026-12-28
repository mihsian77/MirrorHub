package com.mirrorhub.android

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * GitHub OAuth App 的公开 Client ID。Client ID 不是密钥，可以随应用发布；
 * 填入前需在 GitHub 注册 OAuth App，并把回调地址设为 [CALLBACK_URI]。
 * Client Secret 只放在中继服务端环境变量，不进入客户端。
 */
object GitHubOAuth {
    const val CLIENT_ID = ""

    const val AUTHORIZE_URL = "https://github.com/login/oauth/authorize"
    const val ACCESS_TOKEN_URL = "https://github.com/login/oauth/access_token"
    const val CALLBACK_SCHEME = "com.mirrorhub.android"
    const val CALLBACK_HOST = "oauth"
    const val CALLBACK_PATH = "/github/callback"
    const val CALLBACK_URI = "$CALLBACK_SCHEME://$CALLBACK_HOST$CALLBACK_PATH"
    /** 中性中继只负责用服务端保存的 Client Secret 换取/刷新 token，不保存 token。 */
    const val EXCHANGE_URL = "https://mirrorhub-feedback.netlify.app/v1/oauth/github/exchange"
    const val REFRESH_URL = "https://mirrorhub-feedback.netlify.app/v1/oauth/github/refresh"
    /** public_repo 用于星标公开仓库；offline_access 让新 OAuth App 返回可续期的 refresh token。 */
    const val DEFAULT_SCOPE = "public_repo offline_access"
    const val STATE_TTL_MS = 10 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()

    data class PendingLogin(
        val state: String,
        val verifier: String,
        val createdAt: Long = System.currentTimeMillis(),
    )

    sealed class CallbackResult {
        data class Code(val code: String, val state: String) : CallbackResult()
        data class Error(val message: String) : CallbackResult()
    }

    data class TokenCredentials(
        val accessToken: String,
        val refreshToken: String? = null,
        val expiresIn: Long? = null,
        val refreshTokenExpiresIn: Long? = null,
        val scope: String? = null,
    )

    sealed class TokenResult {
        data class Success(val credentials: TokenCredentials) : TokenResult()
        data class Failure(val message: String, val permanent: Boolean = false) : TokenResult()
    }

    @Serializable
    private data class ExchangeRequest(
        val code: String,
        @SerialName("redirect_uri") val redirectUri: String,
        @SerialName("code_verifier") val codeVerifier: String,
    )

    @Serializable
    private data class RefreshRequest(
        @SerialName("refresh_token") val refreshToken: String,
    )

    fun isConfigured(): Boolean = CLIENT_ID.trim().isNotEmpty()

    /** 生成高熵 state；回调时与本地保存的值比对，防止登录 CSRF。 */
    fun generateState(): String = randomToken()

    /** 生成 PKCE code_verifier：43 个 URL-safe 字符（32 字节随机数的 base64url）。 */
    fun generateCodeVerifier(): String = randomToken()

    /** S256 code_challenge = BASE64URL(SHA-256(ASCII(code_verifier)))。 */
    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun randomToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun authorizeUrl(
        clientId: String = CLIENT_ID,
        state: String,
        codeChallenge: String,
        redirectUri: String = CALLBACK_URI,
        scope: String = DEFAULT_SCOPE,
    ): String =
        "$AUTHORIZE_URL?client_id=${enc(clientId.trim())}" +
            "&redirect_uri=${enc(redirectUri)}" +
            "&scope=${enc(scope)}" +
            "&state=${enc(state)}" +
            "&code_challenge=${enc(codeChallenge)}" +
            "&code_challenge_method=S256" +
            "&prompt=select_account"

    fun exchangeBody(
        code: String,
        codeVerifier: String,
        redirectUri: String = CALLBACK_URI,
    ): String = json.encodeToString(ExchangeRequest(code, redirectUri, codeVerifier))

    fun refreshBody(refreshToken: String): String = json.encodeToString(RefreshRequest(refreshToken))

    fun isCallbackUri(uri: String?): Boolean {
        val parsed = runCatching { URI(uri.orEmpty()) }.getOrNull() ?: return false
        return parsed.scheme.equals(CALLBACK_SCHEME, ignoreCase = true) &&
            parsed.host.equals(CALLBACK_HOST, ignoreCase = true) &&
            parsed.path == CALLBACK_PATH &&
            parsed.rawFragment == null
    }

    /** 解析 GitHub 回调；只接受注册的 scheme/host/path，校验通过后由调用方比对 state。 */
    fun parseCallback(uri: String?): CallbackResult {
        val parsed = runCatching { URI(uri.orEmpty()) }.getOrNull()
            ?: return CallbackResult.Error("GitHub 登录回调地址无效")
        if (!isCallbackUri(uri)) return CallbackResult.Error("GitHub 登录回调地址不匹配")
        val params = parseQuery(parsed.rawQuery)
        val err = params["error"]
        if (!err.isNullOrBlank()) {
            return CallbackResult.Error(
                when (err) {
                    "access_denied" -> "已取消 GitHub 授权"
                    else -> params["error_description"]?.takeIf { it.isNotBlank() }
                        ?.let { "GitHub 登录失败：${it.take(160)}" }
                        ?: "GitHub 登录失败：$err"
                }
            )
        }
        val code = params["code"].orEmpty()
        val state = params["state"].orEmpty()
        if (code.isBlank() || state.isBlank()) {
            return CallbackResult.Error("GitHub 登录回调缺少授权码或 state")
        }
        if (code.length > 512 || state.length > 256) {
            return CallbackResult.Error("GitHub 登录回调参数过长")
        }
        return CallbackResult.Code(code, state)
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (part in rawQuery.split('&')) {
            if (part.isEmpty()) continue
            val idx = part.indexOf('=')
            val rawKey = if (idx >= 0) part.substring(0, idx) else part
            val rawValue = if (idx >= 0) part.substring(idx + 1) else ""
            val key = runCatching { URLDecoder.decode(rawKey, "UTF-8") }.getOrNull() ?: continue
            val value = runCatching { URLDecoder.decode(rawValue, "UTF-8") }.getOrNull() ?: continue
            if (key.isNotEmpty() && key !in result) result[key] = value
        }
        return result
    }

    /** 固定长度比较 state，避免普通字符串比较的时序差异。 */
    fun stateMatches(expected: String, actual: String): Boolean {
        if (expected.isEmpty() || actual.isEmpty()) return false
        return MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), actual.toByteArray(Charsets.UTF_8))
    }

    /** 解析中继返回的 token JSON；exchange 和 refresh 共用同一响应结构。 */
    fun parseTokenResponse(code: Int, body: String?): TokenResult {
        if (code == 0) return TokenResult.Failure("GitHub 登录服务连不上，请检查网络后重试")
        val o = runCatching { json.parseToJsonElement(body.orEmpty()).jsonObject }.getOrNull()
            ?: return TokenResult.Failure(
                if (code !in 200..299) "GitHub 登录服务返回 HTTP $code" else "GitHub 登录服务返回了无法识别的数据"
            )
        val err = o.str("error")
        if (!err.isNullOrBlank()) {
            val error = errorMessage(err, o.str("error_description"))
            return TokenResult.Failure(error.first, error.second)
        }
        if (code !in 200..299) return TokenResult.Failure("GitHub 登录服务返回 HTTP $code")
        if (o.str("ok").equals("false", ignoreCase = true)) {
            return TokenResult.Failure("GitHub 登录服务没有返回授权结果")
        }
        val token = o.str("access_token")
        if (token.isNullOrBlank()) return TokenResult.Failure("GitHub 登录服务没有返回 access_token")
        if (token.length > 1024) return TokenResult.Failure("GitHub 登录服务返回的 access_token 异常")
        return TokenResult.Success(
            TokenCredentials(
                accessToken = token,
                refreshToken = o.str("refresh_token")?.takeIf { it.length <= 1024 },
                expiresIn = o.long("expires_in")?.takeIf { it > 0 },
                refreshTokenExpiresIn = o.long("refresh_token_expires_in")?.takeIf { it > 0 },
                scope = o.str("scope")?.take(512),
            )
        )
    }

    private fun errorMessage(error: String, description: String?): Pair<String, Boolean> {
        val desc = description?.trim()?.takeIf { it.isNotEmpty() }?.take(160)
        return when (error) {
            "invalid_grant", "bad_verification_code", "bad_refresh_token" ->
                "GitHub 授权已失效，请重新登录" to true
            "oauth_not_configured" ->
                "GitHub 登录服务端尚未配置 OAuth 应用" to false
            "redirect_uri_mismatch" ->
                "GitHub OAuth 回调地址不匹配，请检查 OAuth App 的 Redirect URI 是否为 $CALLBACK_URI" to false
            "rate_limited", "upstream_rate_limited" ->
                "GitHub 登录请求过于频繁，请稍后再试" to false
            "upstream_unreachable", "upstream_error" ->
                "GitHub 登录服务暂时不可用，请稍后再试" to false
            "invalid_request", "invalid_json", "payload_too_large", "json_required" ->
                "GitHub 登录请求无效，请重新登录" to false
            else -> (desc?.let { "GitHub 登录失败：$it" } ?: "GitHub 登录失败：$error") to false
        }
    }

    private fun JsonObject.str(key: String): String? =
        runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun JsonObject.long(key: String): Long? =
        runCatching { get(key)?.jsonPrimitive?.contentOrNull?.toLongOrNull() }.getOrNull()
}
