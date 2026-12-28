package com.mirrorhub.android

/** GitHub Device Flow 请求体与响应解析回归。 */
internal fun runGitHubOAuthTests() {
    val codeBody = GitHubOAuth.deviceCodeBody(" client 123 ", "public_repo offline_access")
    check("oauth.device.code.client", codeBody.contains("client_id=client%20123"), codeBody)
    check("oauth.device.code.scope", codeBody.contains("scope=public_repo%20offline_access"), codeBody)
    check("oauth.device.code.no.secret", !codeBody.contains("client_secret"), codeBody)

    val deviceTokenBody = GitHubOAuth.deviceTokenBody("client-1", "dev+code/1")
    check("oauth.device.token.client", deviceTokenBody.contains("client_id=client-1"), deviceTokenBody)
    check("oauth.device.token.code", deviceTokenBody.contains("device_code=dev%2Bcode%2F1"), deviceTokenBody)
    check(
        "oauth.device.token.grant",
        deviceTokenBody.contains("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Adevice_code"),
        deviceTokenBody,
    )
    check("oauth.device.token.no.secret", !deviceTokenBody.contains("client_secret"), deviceTokenBody)

    val refreshBody = GitHubOAuth.refreshBody("client-1", "ghr_1")
    check("oauth.refresh.client", refreshBody.contains("client_id=client-1"), refreshBody)
    check("oauth.refresh.grant", refreshBody.contains("grant_type=refresh_token"), refreshBody)
    check("oauth.refresh.token", refreshBody.contains("refresh_token=ghr_1"), refreshBody)
    check("oauth.refresh.no.secret", !refreshBody.contains("client_secret"), refreshBody)

    val deviceCodeJson = """
        {
          "device_code":"3584e4ee4fd4f5a2d4b8a9f5f0f1234567890abc",
          "user_code":"ABCD-1234",
          "verification_uri":"https://github.com/login/device",
          "expires_in":900,
          "interval":5
        }
    """.trimIndent()
    val code = GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson)
    check("oauth.device.code.ok", code is GitHubOAuth.DeviceCodeResult.Success, code.toString())
    code as GitHubOAuth.DeviceCodeResult.Success
    eq("oauth.device.code.device", "3584e4ee4fd4f5a2d4b8a9f5f0f1234567890abc", code.code.deviceCode)
    eq("oauth.device.code.user", "ABCD-1234", code.code.userCode)
    eq("oauth.device.code.verify", GitHubOAuth.VERIFY_URL, code.code.verificationUri)
    eq("oauth.device.code.expires", 900L, code.code.expiresInSeconds)
    eq("oauth.device.code.interval", 5L, code.code.intervalSeconds)

    val badInterval = GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("\"interval\":5", "\"interval\":1"))
    check(
        "oauth.device.code.interval.min",
        badInterval is GitHubOAuth.DeviceCodeResult.Success && badInterval.code.intervalSeconds == 5L,
        badInterval.toString(),
    )
    val hugeInterval = GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("\"interval\":5", "\"interval\":999"))
    check(
        "oauth.device.code.interval.max",
        hugeInterval is GitHubOAuth.DeviceCodeResult.Success && hugeInterval.code.intervalSeconds == 60L,
        hugeInterval.toString(),
    )
    check("oauth.device.code.missing.expires", GitHubOAuth.parseDeviceCodeResponse(200, """{"device_code":"d","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device"}""") is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.bad.expires", GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("900", "0")) is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.missing.device", GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("\"device_code\":\"3584e4ee4fd4f5a2d4b8a9f5f0f1234567890abc\",", "")) is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.long.device", GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("3584e4ee4fd4f5a2d4b8a9f5f0f1234567890abc", "d".repeat(600))) is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.bad.user", GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("ABCD-1234", "ABCD 1234")) is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.empty.body", GitHubOAuth.parseDeviceCodeResponse(200, "") is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.http", GitHubOAuth.parseDeviceCodeResponse(500, null) is GitHubOAuth.DeviceCodeResult.Failure)
    check("oauth.device.code.network", GitHubOAuth.parseDeviceCodeResponse(0, null) is GitHubOAuth.DeviceCodeResult.Failure)

    val untrustedUris = listOf(
        "http://github.com/login/device",
        "https://evil.com/login/device",
        "https://github.com.evil.com/login/device",
        "https://github.com:443/login/device",
        "https://github.com/login/device?next=evil",
        "https://github.com/login/device#frag",
        "https://user@github.com/login/device",
        "https://github.com/login/device/extra",
    )
    untrustedUris.forEachIndexed { index, uri ->
        val r = GitHubOAuth.parseDeviceCodeResponse(200, deviceCodeJson.replace("https://github.com/login/device", uri))
        check("oauth.device.code.untrusted.$index", r is GitHubOAuth.DeviceCodeResult.Failure, r.toString())
    }

    val disabled = GitHubOAuth.parseDeviceCodeResponse(400, """{"error":"device_flow_disabled","error_description":"Device flow is disabled"}""")
    check("oauth.device.code.disabled", disabled is GitHubOAuth.DeviceCodeResult.Failure && disabled.message.contains("Device Flow"), disabled.toString())
    val rate = GitHubOAuth.parseDeviceCodeResponse(429, """{"error":"rate_limited"}""")
    check("oauth.device.code.rate", rate is GitHubOAuth.DeviceCodeResult.Failure && rate.message.contains("频繁"), rate.toString())

    val pending = GitHubOAuth.parseDeviceTokenResponse(200, """{"error":"authorization_pending"}""")
    check("oauth.device.poll.pending", pending is GitHubOAuth.DeviceTokenResult.Pending && !pending.slowDown, pending.toString())
    val slow = GitHubOAuth.parseDeviceTokenResponse(200, """{"error":"slow_down"}""")
    check("oauth.device.poll.slow", slow is GitHubOAuth.DeviceTokenResult.Pending && slow.slowDown, slow.toString())
    val expired = GitHubOAuth.parseDeviceTokenResponse(400, """{"error":"expired_token"}""")
    check("oauth.device.poll.expired", expired is GitHubOAuth.DeviceTokenResult.Failure && expired.permanent && expired.message.contains("过期"), expired.toString())
    val denied = GitHubOAuth.parseDeviceTokenResponse(400, """{"error":"access_denied"}""")
    check("oauth.device.poll.denied", denied is GitHubOAuth.DeviceTokenResult.Failure && denied.permanent && denied.message.contains("取消"), denied.toString())
    val disabledToken = GitHubOAuth.parseDeviceTokenResponse(400, """{"error":"device_flow_disabled"}""")
    check("oauth.device.poll.disabled", disabledToken is GitHubOAuth.DeviceTokenResult.Failure && disabledToken.permanent, disabledToken.toString())
    val badClient = GitHubOAuth.parseDeviceTokenResponse(401, """{"error":"incorrect_client_credentials"}""")
    check("oauth.device.poll.client", badClient is GitHubOAuth.DeviceTokenResult.Failure && badClient.permanent && badClient.message.contains("Client ID"), badClient.toString())
    val ratePoll = GitHubOAuth.parseDeviceTokenResponse(429, """{"error":"rate_limited"}""")
    check("oauth.device.poll.rate", ratePoll is GitHubOAuth.DeviceTokenResult.Failure && !ratePoll.permanent && ratePoll.message.contains("频繁"), ratePoll.toString())
    check("oauth.device.poll.network", GitHubOAuth.parseDeviceTokenResponse(0, null) is GitHubOAuth.DeviceTokenResult.Failure)
    check("oauth.device.poll.bad.json", GitHubOAuth.parseDeviceTokenResponse(200, "no") is GitHubOAuth.DeviceTokenResult.Failure)
    check("oauth.device.poll.http", GitHubOAuth.parseDeviceTokenResponse(500, null) is GitHubOAuth.DeviceTokenResult.Failure)
    check("oauth.device.poll.missing.token", GitHubOAuth.parseDeviceTokenResponse(200, "{}") is GitHubOAuth.DeviceTokenResult.Failure)

    val tokenJson = """
        {
          "access_token":"gho_test",
          "token_type":"bearer",
          "scope":"public_repo,offline_access",
          "expires_in":28800,
          "refresh_token":"ghr_test",
          "refresh_token_expires_in":15897600,
          "unexpected":"x"
        }
    """.trimIndent()
    val token = GitHubOAuth.parseDeviceTokenResponse(200, tokenJson)
    check("oauth.device.poll.token", token is GitHubOAuth.DeviceTokenResult.Success, token.toString())
    token as GitHubOAuth.DeviceTokenResult.Success
    eq("oauth.device.poll.access", "gho_test", token.credentials.accessToken)
    eq("oauth.device.poll.refresh", "ghr_test", token.credentials.refreshToken)
    eq("oauth.device.poll.expires", 28800L, token.credentials.expiresIn)
    eq("oauth.device.poll.refresh.expires", 15897600L, token.credentials.refreshTokenExpiresIn)
    eq("oauth.device.poll.scope", "public_repo,offline_access", token.credentials.scope)

    // 非过期型 OAuth App 不返回 expires_in/refresh_token，也应正常登录。
    val simple = GitHubOAuth.parseDeviceTokenResponse(200, """{"access_token":"gho_simple","scope":"public_repo"}""")
    check("oauth.device.poll.simple", simple is GitHubOAuth.DeviceTokenResult.Success && simple.credentials.refreshToken == null, simple.toString())
    check("oauth.device.poll.bad.type", GitHubOAuth.parseDeviceTokenResponse(200, """{"access_token":{}}""") is GitHubOAuth.DeviceTokenResult.Failure)
    check("oauth.device.poll.too.long", GitHubOAuth.parseDeviceTokenResponse(200, """{"access_token":"${"a".repeat(2000)}"}""") is GitHubOAuth.DeviceTokenResult.Failure)

    val refreshed = GitHubOAuth.parseTokenResponse(200, tokenJson)
    check("oauth.refresh.ok", refreshed is GitHubOAuth.TokenResult.Success, refreshed.toString())
    refreshed as GitHubOAuth.TokenResult.Success
    eq("oauth.refresh.access", "gho_test", refreshed.credentials.accessToken)
    val badRefresh = GitHubOAuth.parseTokenResponse(400, """{"error":"bad_refresh_token"}""")
    check("oauth.refresh.invalid", badRefresh is GitHubOAuth.TokenResult.Failure && badRefresh.permanent, badRefresh.toString())
    val badGrant = GitHubOAuth.parseTokenResponse(400, """{"error":"invalid_grant"}""")
    check("oauth.refresh.grant", badGrant is GitHubOAuth.TokenResult.Failure && badGrant.permanent, badGrant.toString())
    val notConfigured = GitHubOAuth.parseTokenResponse(401, """{"error":"incorrect_client_credentials"}""")
    check("oauth.refresh.client", notConfigured is GitHubOAuth.TokenResult.Failure && notConfigured.message.contains("Client ID"), notConfigured.toString())
    check("oauth.refresh.missing", GitHubOAuth.parseTokenResponse(200, "{}") is GitHubOAuth.TokenResult.Failure)
    check("oauth.refresh.bad.json", GitHubOAuth.parseTokenResponse(200, "no") is GitHubOAuth.TokenResult.Failure)
    check("oauth.refresh.http", GitHubOAuth.parseTokenResponse(500, null) is GitHubOAuth.TokenResult.Failure)

    eq("oauth.endpoint.device", "https://github.com/login/device/code", GitHubOAuth.DEVICE_CODE_URL)
    eq("oauth.endpoint.token", "https://github.com/login/oauth/access_token", GitHubOAuth.ACCESS_TOKEN_URL)
    eq("oauth.endpoint.verify", "https://github.com/login/device", GitHubOAuth.VERIFY_URL)
    check("oauth.scope.public.repo", GitHubOAuth.DEFAULT_SCOPE.split(' ').contains("public_repo"))
    check("oauth.scope.offline", GitHubOAuth.DEFAULT_SCOPE.split(' ').contains("offline_access"))
}