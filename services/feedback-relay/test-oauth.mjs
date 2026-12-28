import assert from "node:assert/strict";
import oauthHandler, { config } from "./netlify/functions/oauth.mjs";

assert.deepEqual(config.path, ["/v1/oauth/github/exchange", "/v1/oauth/github/refresh"]);
assert.deepEqual(config.rateLimit, { windowLimit: 10, windowSize: 60, aggregateBy: ["ip", "domain"] });

const exchangeUrl = "https://mirrorhub-feedback.netlify.app/v1/oauth/github/exchange";
const refreshUrl = "https://mirrorhub-feedback.netlify.app/v1/oauth/github/refresh";
const ip = { "x-nf-client-connection-ip": "203.0.113.50" };
const originalFetch = globalThis.fetch;
let calls = [];
let reply = null;

globalThis.fetch = async (url, init) => {
  calls.push({ url, init });
  if (typeof reply === "function") return reply(url, init);
  return new Response(JSON.stringify(reply), { status: 200 });
};

function post(url, body, headers = {}) {
  return oauthHandler(new Request(url, {
    method: "POST",
    headers: { "Content-Type": "application/json", ...ip, ...headers },
    body: typeof body === "string" ? body : JSON.stringify(body),
  }));
}

let res = await post(exchangeUrl, { code: "abc", redirect_uri: "com.mirrorhub.android://oauth/github/callback", code_verifier: "a".repeat(43) });
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "oauth_not_configured");

process.env.GITHUB_OAUTH_CLIENT_ID = "client-id-test";
process.env.GITHUB_OAUTH_CLIENT_SECRET = "client-secret-test";

res = await oauthHandler(new Request(exchangeUrl, { method: "GET" }));
assert.equal(res.status, 405);

res = await post(exchangeUrl, { code: "abc" }, { "Content-Type": "text/plain" });
assert.equal(res.status, 415);
assert.equal((await res.json()).error, "json_required");

// 成功换取 token：检查请求参数完整、响应只带白名单字段，且不泄漏额外字段。
calls = [];
reply = {
  access_token: "gho_access_1",
  token_type: "bearer",
  scope: "public_repo,offline_access",
  expires_in: 28800,
  refresh_token: "ghr_refresh_1",
  refresh_token_expires_in: 15897600,
  unexpected_secret: "must-not-leak",
};
res = await post(exchangeUrl, {
  code: "code-123",
  redirect_uri: "com.mirrorhub.android://oauth/github/callback",
  code_verifier: "v".repeat(43),
});
assert.equal(res.status, 200);
const exchanged = await res.json();
assert.equal(exchanged.ok, true);
assert.equal(exchanged.access_token, "gho_access_1");
assert.equal(exchanged.refresh_token, "ghr_refresh_1");
assert.equal(exchanged.expires_in, 28800);
assert.equal("unexpected_secret" in exchanged, false);
assert.equal(res.headers.get("cache-control"), "no-store");
assert.equal(calls.length, 1);
assert.equal(calls[0].url, "https://github.com/login/oauth/access_token");
assert.equal(calls[0].init.method, "POST");
assert.equal(calls[0].init.headers.Accept, "application/json");
const sent = new URLSearchParams(calls[0].init.body);
assert.equal(sent.get("client_id"), "client-id-test");
assert.equal(sent.get("client_secret"), "client-secret-test");
assert.equal(sent.get("code"), "code-123");
assert.equal(sent.get("redirect_uri"), "com.mirrorhub.android://oauth/github/callback");
assert.equal(sent.get("code_verifier"), "v".repeat(43));

// redirect_uri 固定校验；verifier 必须符合 PKCE 长度/字符集。
calls = [];
res = await post(exchangeUrl, {
  code: "code-123",
  redirect_uri: "https://evil.example/callback",
  code_verifier: "v".repeat(43),
});
assert.equal(res.status, 400);
assert.equal((await res.json()).error, "redirect_uri_mismatch");

res = await post(exchangeUrl, {
  code: "code-123",
  redirect_uri: "com.mirrorhub.android://oauth/github/callback",
  code_verifier: "too-short",
});
assert.equal(res.status, 400);
assert.equal((await res.json()).error, "invalid_request");
assert.equal(calls.length, 0);

// 授权码失效映射为 invalid_grant，错误响应不能带 client_secret。
calls = [];
reply = { error: "bad_verification_code", error_description: "The code passed is incorrect or expired." };
res = await post(exchangeUrl, {
  code: "used-code",
  redirect_uri: "com.mirrorhub.android://oauth/github/callback",
  code_verifier: "v".repeat(43),
});
let text = await res.text();
assert.equal(res.status, 400);
assert.equal(JSON.parse(text).error, "invalid_grant");
assert.equal(text.includes("client-secret-test"), false);

// 服务端凭据配置错误映射为 oauth_not_configured。
calls = [];
reply = { error: "incorrect_client_credentials" };
res = await post(exchangeUrl, {
  code: "code-123",
  redirect_uri: "com.mirrorhub.android://oauth/github/callback",
  code_verifier: "v".repeat(43),
});
text = await res.text();
assert.equal(res.status, 503);
assert.equal(JSON.parse(text).error, "oauth_not_configured");
assert.equal(text.includes("client-secret-test"), false);

// refresh：grant_type=refresh_token，返回轮换后的 refresh token。
calls = [];
reply = { access_token: "gho_access_2", refresh_token: "ghr_refresh_2", expires_in: 28800, refresh_token_expires_in: 15897600 };
res = await post(refreshUrl, { refresh_token: "ghr_refresh_1" });
assert.equal(res.status, 200);
const refreshed = await res.json();
assert.equal(refreshed.access_token, "gho_access_2");
assert.equal(refreshed.refresh_token, "ghr_refresh_2");
const refreshSent = new URLSearchParams(calls[0].init.body);
assert.equal(refreshSent.get("grant_type"), "refresh_token");
assert.equal(refreshSent.get("refresh_token"), "ghr_refresh_1");
assert.equal(refreshSent.get("client_secret"), "client-secret-test");

// 刷新令牌失效同样映射为 invalid_grant。
reply = { error: "bad_refresh_token" };
res = await post(refreshUrl, { refresh_token: "old" });
assert.equal(res.status, 400);
assert.equal((await res.json()).error, "invalid_grant");

// 请求体超限与非法 JSON。
res = await post(refreshUrl, "x".repeat(9000));
assert.equal(res.status, 413);
assert.equal((await res.json()).error, "payload_too_large");
res = await post(refreshUrl, "{bad json");
assert.equal(res.status, 400);
assert.equal((await res.json()).error, "invalid_json");

// 上游网络失败返回 503，不泄露内部异常。
reply = () => { throw new Error("network down"); };
res = await post(refreshUrl, { refresh_token: "ghr_refresh_1" });
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "upstream_unreachable");

// 同一 IP 每分钟最多 10 次；超过后返回 429 且不再请求上游。
calls = [];
reply = { access_token: "gho_access_3", refresh_token: "ghr_refresh_3", expires_in: 28800 };
const limiterIp = { "x-nf-client-connection-ip": "203.0.113.51" };
for (let i = 0; i < 10; i++) {
  res = await post(refreshUrl, { refresh_token: "x" }, limiterIp);
  assert.equal(res.status, 200);
}
res = await post(refreshUrl, { refresh_token: "x" }, limiterIp);
assert.equal(res.status, 429);
assert.equal((await res.json()).error, "rate_limited");
assert.equal(calls.length, 10);

delete process.env.GITHUB_OAUTH_CLIENT_ID;
delete process.env.GITHUB_OAUTH_CLIENT_SECRET;
globalThis.fetch = originalFetch;
console.log("oauth relay tests passed");
