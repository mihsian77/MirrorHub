package com.mirrorhub.android

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLEncoder

/**
 * GitHub OAuth App Device Flow 的公开配置与响应解析。
 *
 * Device Flow 不需要 Client Secret：设备码申请、token 换取与 refresh 都直连 github.com。
 * 需要在 GitHub 注册 OAuth App 并开启 Device Flow，把公开的 Client ID 填到 [CLIENT_ID]。
 */
object GitHubOAuth {
    const val CLIENT_ID = "Ov23lizcGmfT5NEus7BO"

    const val DEVICE_CODE_URL = "https://github.com/login/device/code"
    const val ACCESS_TOKEN_URL = "https://github.com/login/oauth/access_token"
    const val VERIFY_URL = "https://github.com/login/device"
    const val DEVICE_GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"
    /** public_repo 用于星标公开仓库；offline_access 让 GitHub 签发可续期的 refresh token。 */
    const val DEFAULT_SCOPE = "public_repo offline_access"
    const val DEFAULT_INTERVAL_SECONDS = 5L

    private val json = Json { ignoreUnknownKeys = true }

    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val expiresInSeconds: Long,
        val intervalSeconds: Long,
    )

    sealed class DeviceCodeResult {
        data class Success(val code: DeviceCode) : DeviceCodeResult()
        data class Failure(val message: String, val permanent: Boolean = false) : DeviceCodeResult()
    }

    sealed class DeviceTokenResult {
        data class Success(val credentials: TokenCredentials) : DeviceTokenResult()
        data class Pending(val slowDown: Boolean = false) : DeviceTokenResult()
        data class Failure(val message: String, val permanent: Boolean = false) : DeviceTokenResult()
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

    fun isConfigured(): Boolean = CLIENT_ID.trim().isNotEmpty()

    private fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun deviceCodeBody(
        clientId: String = CLIENT_ID,
        scope: String = DEFAULT_SCOPE,
    ): String = "client_id=${enc(clientId.trim())}&scope=${enc(scope)}"

    fun deviceTokenBody(clientId: String, deviceCode: String): String =
        "client_id=${enc(clientId.trim())}" +
            "&device_code=${enc(deviceCode)}" +
            "&grant_type=${enc(DEVICE_GRANT_TYPE)}"

    /** Device Flow 签发的 refresh token 续期时不需要 Client Secret。 */
    fun refreshBody(clientId: String, refreshToken: String): String =
        "client_id=${enc(clientId.trim())}" +
            "&grant_type=refresh_token" +
            "&refresh_token=${enc(refreshToken)}"

    /** 解析设备码响应；verification_uri 只接受 GitHub 官方验证页，不使用任意跳转地址。 */
    fun parseDeviceCodeResponse(code: Int, body: String?): DeviceCodeResult {
        if (code == 0) return DeviceCodeResult.Failure("GitHub 登录服务连不上，请检查网络后重试")
        val o = runCatching { json.parseToJsonElement(body.orEmpty()).jsonObject }.getOrNull()
            ?: return DeviceCodeResult.Failure(
                if (code !in 200..299) "GitHub 登录服务返回 HTTP $code" else "GitHub 登录服务返回了无法识别的数据"
            )
        val err = o.str("error")
        if (!err.isNullOrBlank()) {
            val mapped = errorMessage(err, o.str("error_description"))
            return DeviceCodeResult.Failure(mapped.first, mapped.second)
        }
        if (code !in 200..299) return DeviceCodeResult.Failure("GitHub 登录服务返回 HTTP $code")
        val deviceCode = o.str("device_code")
        val userCode = o.str("user_code")
        val verifyUri = o.str("verification_uri")
        if (deviceCode.isNullOrBlank() || deviceCode.length > 512) {
            return DeviceCodeResult.Failure("GitHub 没有返回有效的设备码")
        }
        if (userCode.isNullOrBlank() || !userCode.matches(Regex("[A-Za-z0-9-]{4,16}"))) {
            return DeviceCodeResult.Failure("GitHub 没有返回有效的验证码")
        }
        if (!isTrustedVerifyUri(verifyUri)) {
            return DeviceCodeResult.Failure("GitHub 返回的授权地址不受信任")
        }
        val expiresIn = o.long("expires_in")?.takeIf { it in 1..86_400 }
            ?: return DeviceCodeResult.Failure("GitHub 返回的设备码有效期异常")
        val interval = o.long("interval")?.takeIf { it > 0 }?.coerceIn(5, 60) ?: DEFAULT_INTERVAL_SECONDS
        return DeviceCodeResult.Success(
            DeviceCode(
                deviceCode = deviceCode,
                userCode = userCode,
                verificationUri = VERIFY_URL,
                expiresInSeconds = expiresIn,
                intervalSeconds = interval,
            )
        )
    }

    private fun isTrustedVerifyUri(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val parsed = runCatching { URI(raw) }.getOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true) &&
            parsed.host.equals("github.com", ignoreCase = true) &&
            parsed.port == -1 &&
            parsed.userInfo == null &&
            parsed.path == "/login/device" &&
            parsed.rawQuery == null &&
            parsed.rawFragment == null
    }

    /** 解析轮询换 token 响应；authorization_pending / slow_down 不是错误，继续等待用户授权。 */
    fun parseDeviceTokenResponse(code: Int, body: String?): DeviceTokenResult {
        if (code == 0) return DeviceTokenResult.Failure("GitHub 登录服务连不上，请检查网络后重试")
        val o = runCatching { json.parseToJsonElement(body.orEmpty()).jsonObject }.getOrNull()
            ?: return DeviceTokenResult.Failure(
                if (code !in 200..299) "GitHub 登录服务返回 HTTP $code" else "GitHub 登录服务返回了无法识别的数据"
            )
        val err = o.str("error")
        if (!err.isNullOrBlank()) {
            return when (err) {
                "authorization_pending" -> DeviceTokenResult.Pending(slowDown = false)
                "slow_down" -> DeviceTokenResult.Pending(slowDown = true)
                "expired_token" -> DeviceTokenResult.Failure("GitHub 授权已过期，请重新获取验证码", permanent = true)
                "access_denied" -> DeviceTokenResult.Failure("已取消 GitHub 授权", permanent = true)
                "device_flow_disabled", "unauthorized_client" ->
                    DeviceTokenResult.Failure("GitHub OAuth App 未启用 Device Flow，请检查应用设置", permanent = true)
                "incorrect_client_credentials" ->
                    DeviceTokenResult.Failure("GitHub OAuth Client ID 配置不正确", permanent = true)
                "rate_limited" ->
                    DeviceTokenResult.Failure("GitHub 请求过于频繁，请稍后重试", permanent = false)
                else -> errorMessage(err, o.str("error_description")).let {
                    DeviceTokenResult.Failure(it.first, it.second)
                }
            }
        }
        if (code !in 200..299) return DeviceTokenResult.Failure("GitHub 登录服务返回 HTTP $code")
        val credentials = parseCredentials(o)
            ?: return DeviceTokenResult.Failure("GitHub 登录服务没有返回有效的 access_token")
        return DeviceTokenResult.Success(credentials)
    }

    /** 解析 refresh token 响应；Device Flow 刷新不需要 Client Secret。 */
    fun parseTokenResponse(code: Int, body: String?): TokenResult {
        if (code == 0) return TokenResult.Failure("GitHub 登录服务连不上，请检查网络后重试")
        val o = runCatching { json.parseToJsonElement(body.orEmpty()).jsonObject }.getOrNull()
            ?: return TokenResult.Failure(
                if (code !in 200..299) "GitHub 登录服务返回 HTTP $code" else "GitHub 登录服务返回了无法识别的数据"
            )
        val err = o.str("error")
        if (!err.isNullOrBlank()) {
            val mapped = errorMessage(err, o.str("error_description"))
            return TokenResult.Failure(mapped.first, mapped.second)
        }
        if (code !in 200..299) return TokenResult.Failure("GitHub 登录服务返回 HTTP $code")
        val credentials = parseCredentials(o)
            ?: return TokenResult.Failure("GitHub 登录服务没有返回有效的 access_token")
        return TokenResult.Success(credentials)
    }

    private fun parseCredentials(o: JsonObject): TokenCredentials? {
        val token = o.str("access_token") ?: return null
        if (token.length > 1024) return null
        return TokenCredentials(
            accessToken = token,
            refreshToken = o.str("refresh_token")?.takeIf { it.length <= 1024 },
            expiresIn = o.long("expires_in")?.takeIf { it > 0 },
            refreshTokenExpiresIn = o.long("refresh_token_expires_in")?.takeIf { it > 0 },
            scope = o.str("scope")?.take(512),
        )
    }

    private fun errorMessage(error: String, description: String?): Pair<String, Boolean> {
        val desc = description?.trim()?.takeIf { it.isNotEmpty() }?.take(160)
        return when (error) {
            "bad_refresh_token", "invalid_grant", "expired_token" ->
                "GitHub 授权已失效，请重新登录" to true
            "access_denied" ->
                "已取消 GitHub 授权" to true
            "device_flow_disabled", "unsupported_grant_type", "unauthorized_client" ->
                "GitHub OAuth App 未启用 Device Flow，请检查应用设置" to true
            "incorrect_client_credentials" ->
                "GitHub OAuth Client ID 配置不正确" to true
            "rate_limited" ->
                "GitHub 请求过于频繁，请稍后再试" to false
            else -> (desc?.let { "GitHub 登录失败：$it" } ?: "GitHub 登录失败：$error") to false
        }
    }

    private fun JsonObject.str(key: String): String? =
        runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun JsonObject.long(key: String): Long? =
        runCatching { get(key)?.jsonPrimitive?.contentOrNull?.toLongOrNull() }.getOrNull()
}