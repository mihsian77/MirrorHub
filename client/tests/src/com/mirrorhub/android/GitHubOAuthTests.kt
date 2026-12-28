package com.mirrorhub.android

/** GitHub 标准 OAuth 网页授权（authorization code + PKCE）与 token 解析回归。 */
internal fun runGitHubOAuthTests() {
    // RFC 7636 示例向量
    eq(
        "oauth.pkce.vector",
        "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
        GitHubOAuth.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
    )
    val state = GitHubOAuth.generateState()
    val verifier = GitHubOAuth.generateCodeVerifier()
    eq("oauth.state.len", 43, state.length)
    eq("oauth.verifier.len", 43, verifier.length)
    check("oauth.state.chars", state.matches(Regex("[A-Za-z0-9_-]+")), state)
    check("oauth.verifier.chars", verifier.matches(Regex("[A-Za-z0-9._~-]+")), verifier)
    check("oauth.state.unique", state != GitHubOAuth.generateState(), state)

    val authorize = GitHubOAuth.authorizeUrl(
        clientId = " client 123 ",
        state = state,
        codeChallenge = GitHubOAuth.codeChallenge(verifier),
    )
    check("oauth.authorize.base", authorize.startsWith("https://github.com/login/oauth/authorize?"), authorize)
    check("oauth.authorize.client", authorize.contains("client_id=client%20123"), authorize)
    check("oauth.authorize.redirect", authorize.contains("redirect_uri=com.mirrorhub.android%3A%2F%2Foauth%2Fgithub%2Fcallback"), authorize)
    check("oauth.authorize.scope", authorize.contains("scope=public_repo%20offline_access"), authorize)
    check("oauth.authorize.state", authorize.contains("state=$state"), authorize)
    check("oauth.authorize.pkce", authorize.contains("code_challenge=${GitHubOAuth.codeChallenge(verifier)}&code_challenge_method=S256"), authorize)
    check("oauth.authorize.prompt", authorize.endsWith("&prompt=select_account"), authorize)

    val exchange = GitHubOAuth.exchangeBody("code-1", verifier)
    check("oauth.exchange.code", exchange.contains("\"code\":\"code-1\""), exchange)
    check("oauth.exchange.redirect", exchange.contains("\"redirect_uri\":\"${GitHubOAuth.CALLBACK_URI}\""), exchange)
    check("oauth.exchange.verifier", exchange.contains("\"code_verifier\":\"$verifier\""), exchange)
    check("oauth.exchange.no.secret", !exchange.contains("client_secret"), exchange)
    val refresh = GitHubOAuth.refreshBody("ghr_1")
    check("oauth.refresh.token", refresh.contains("\"refresh_token\":\"ghr_1\""), refresh)
    check("oauth.refresh.no.secret", !refresh.contains("client_secret"), refresh)

    val callbackUri = "com.mirrorhub.android://oauth/github/callback?code=abc123&state=s1"
    check("oauth.callback.match", GitHubOAuth.isCallbackUri(callbackUri))
    check("oauth.callback.match.query", GitHubOAuth.isCallbackUri("$callbackUri&x=y"))
    check("oauth.callback.reject.scheme", !GitHubOAuth.isCallbackUri("https://oauth/github/callback?code=1&state=2"))
    check("oauth.callback.reject.host", !GitHubOAuth.isCallbackUri("com.mirrorhub.android://evil/github/callback?code=1&state=2"))
    check("oauth.callback.reject.path", !GitHubOAuth.isCallbackUri("com.mirrorhub.android://oauth/github/other?code=1&state=2"))
    check("oauth.callback.reject.fragment", !GitHubOAuth.isCallbackUri("$callbackUri#frag"))
    check("oauth.callback.reject.null", !GitHubOAuth.isCallbackUri(null))

    val ok = GitHubOAuth.parseCallback(callbackUri)
    check("oauth.callback.ok", ok is GitHubOAuth.CallbackResult.Code, ok.toString())
    eq("oauth.callback.code", "abc123", (ok as GitHubOAuth.CallbackResult.Code).code)
    eq("oauth.callback.state", "s1", ok.state)

    val denied = GitHubOAuth.parseCallback("com.mirrorhub.android://oauth/github/callback?error=access_denied")
    check("oauth.callback.denied", denied is GitHubOAuth.CallbackResult.Error && denied.message.contains("取消"), denied.toString())
    check("oauth.callback.missing", GitHubOAuth.parseCallback("com.mirrorhub.android://oauth/github/callback?code=1") is GitHubOAuth.CallbackResult.Error)
    check("oauth.callback.bad", GitHubOAuth.parseCallback("https://evil.example/") is GitHubOAuth.CallbackResult.Error)
    val longState = GitHubOAuth.parseCallback("com.mirrorhub.android://oauth/github/callback?code=1&state=${"s".repeat(300)}")
    check("oauth.callback.long.state", longState is GitHubOAuth.CallbackResult.Error, longState.toString())

    check("oauth.state.match", GitHubOAuth.stateMatches("state-1", "state-1"))
    check("oauth.state.mismatch", !GitHubOAuth.stateMatches("state-1", "state-2"))
    check("oauth.state.empty", !GitHubOAuth.stateMatches("", ""))

    val token = GitHubOAuth.parseTokenResponse(
        200,
        """{"access_token":"gho_test","token_type":"bearer","scope":"public_repo,offline_access","expires_in":28800,"refresh_token":"ghr_test","refresh_token_expires_in":15897600,"unexpected":"x"}""",
    )
    check("oauth.token.ok", token is GitHubOAuth.TokenResult.Success, token.toString())
    token as GitHubOAuth.TokenResult.Success
    eq("oauth.token.access", "gho_test", token.credentials.accessToken)
    eq("oauth.token.refresh", "ghr_test", token.credentials.refreshToken)
    eq("oauth.token.expires", 28800L, token.credentials.expiresIn)
    eq("oauth.token.refresh.expires", 15897600L, token.credentials.refreshTokenExpiresIn)
    eq("oauth.token.scope", "public_repo,offline_access", token.credentials.scope)

    // 非过期型 OAuth App 不返回 expires_in/refresh_token，也应正常登录。
    val simple = GitHubOAuth.parseTokenResponse(200, """{"access_token":"gho_simple","scope":"public_repo"}""")
    check("oauth.token.simple", simple is GitHubOAuth.TokenResult.Success && simple.credentials.refreshToken == null, simple.toString())
    check("oauth.token.missing", GitHubOAuth.parseTokenResponse(200, "{}") is GitHubOAuth.TokenResult.Failure)
    check("oauth.token.bad.json", GitHubOAuth.parseTokenResponse(200, "no") is GitHubOAuth.TokenResult.Failure)
    check("oauth.token.http", GitHubOAuth.parseTokenResponse(500, null) is GitHubOAuth.TokenResult.Failure)
    check("oauth.token.bad.type", GitHubOAuth.parseTokenResponse(200, """{"access_token":{}}""") is GitHubOAuth.TokenResult.Failure)
    check("oauth.token.too.long", GitHubOAuth.parseTokenResponse(200, """{"access_token":"${"a".repeat(2000)}"}""") is GitHubOAuth.TokenResult.Failure)

    val expired = GitHubOAuth.parseTokenResponse(400, """{"error":"invalid_grant"}""")
    check("oauth.token.invalid.grant", expired is GitHubOAuth.TokenResult.Failure && expired.permanent, expired.toString())
    val badRefresh = GitHubOAuth.parseTokenResponse(400, """{"error":"bad_refresh_token"}""")
    check("oauth.token.bad.refresh", badRefresh is GitHubOAuth.TokenResult.Failure && badRefresh.permanent, badRefresh.toString())
    val notConfigured = GitHubOAuth.parseTokenResponse(503, """{"ok":false,"error":"oauth_not_configured"}""")
    check(
        "oauth.token.not.configured",
        notConfigured is GitHubOAuth.TokenResult.Failure && !notConfigured.permanent && notConfigured.message.contains("配置"),
        notConfigured.toString(),
    )
    val mismatch = GitHubOAuth.parseTokenResponse(400, """{"ok":false,"error":"redirect_uri_mismatch"}""")
    check(
        "oauth.token.redirect.mismatch",
        mismatch is GitHubOAuth.TokenResult.Failure && mismatch.message.contains(GitHubOAuth.CALLBACK_URI),
        mismatch.toString(),
    )
    val rate = GitHubOAuth.parseTokenResponse(429, """{"ok":false,"error":"rate_limited"}""")
    check("oauth.token.rate", rate is GitHubOAuth.TokenResult.Failure && rate.message.contains("频繁"), rate.toString())
    val badJsonWrapper = GitHubOAuth.parseTokenResponse(200, """{"ok":false,"error":"upstream_error"}""")
    check("oauth.token.upstream", badJsonWrapper is GitHubOAuth.TokenResult.Failure, badJsonWrapper.toString())

    // 客户端不能持有 Client Secret；固定端点与回调地址。
    eq("oauth.endpoint.authorize", "https://github.com/login/oauth/authorize", GitHubOAuth.AUTHORIZE_URL)
    eq("oauth.endpoint.token", "https://github.com/login/oauth/access_token", GitHubOAuth.ACCESS_TOKEN_URL)
    eq("oauth.endpoint.exchange", "https://mirrorhub-feedback.netlify.app/v1/oauth/github/exchange", GitHubOAuth.EXCHANGE_URL)
    eq("oauth.endpoint.refresh", "https://mirrorhub-feedback.netlify.app/v1/oauth/github/refresh", GitHubOAuth.REFRESH_URL)
    eq("oauth.endpoint.callback", "com.mirrorhub.android://oauth/github/callback", GitHubOAuth.CALLBACK_URI)
    check("oauth.scope.public.repo", GitHubOAuth.DEFAULT_SCOPE.split(' ').contains("public_repo"))
    check("oauth.scope.offline", GitHubOAuth.DEFAULT_SCOPE.split(' ').contains("offline_access"))
}
