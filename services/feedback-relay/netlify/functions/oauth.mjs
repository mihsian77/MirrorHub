// GitHub OAuth token 中继：客户端只拿公开 Client ID 发起网页授权，
// 一次性授权码 + PKCE verifier 在这里用服务端 Client Secret 换取 token。
// 不记录请求正文、不写日志、不保存 token；只把 GitHub 返回的字段白名单转发给客户端。

const EXCHANGE_PATH = "/v1/oauth/github/exchange";
const REFRESH_PATH = "/v1/oauth/github/refresh";
const REDIRECT_URI = "com.mirrorhub.android://oauth/github/callback";
const TOKEN_URL = "https://github.com/login/oauth/access_token";
const MAX_BODY_BYTES = 8192;
const LIMIT = 10;
const WINDOW_MS = 60_000;

export const config = {
  path: [EXCHANGE_PATH, REFRESH_PATH],
  // Netlify 平台侧限流：每个 IP 每 60 秒最多 10 次；函数内内存限流作为第二层。
  rateLimit: {
    windowLimit: LIMIT,
    windowSize: 60,
    aggregateBy: ["ip", "domain"],
  },
};

const localLimiter = createRateLimiter(LIMIT, WINDOW_MS);

export default async function handler(request) {
  if (request.method !== "POST") return json({ ok: false, error: "method_not_allowed" }, 405, { Allow: "POST" });
  const url = new URL(request.url);
  const kind = url.pathname === EXCHANGE_PATH ? "exchange" : url.pathname === REFRESH_PATH ? "refresh" : null;
  if (!kind) return json({ ok: false, error: "not_found" }, 404);

  const clientId = (process.env.GITHUB_OAUTH_CLIENT_ID || "").trim();
  const clientSecret = (process.env.GITHUB_OAUTH_CLIENT_SECRET || "").trim();
  if (!clientId || !clientSecret) {
    return json({ ok: false, error: "oauth_not_configured" }, 503);
  }

  const clientIp = (request.headers.get("x-nf-client-connection-ip") || "").trim() || "unknown";
  const limited = await localLimiter.limit({ key: `${kind}:${clientIp}` });
  if (!limited.success) return json({ ok: false, error: "rate_limited" }, 429, { "Retry-After": "60" });

  const contentType = (request.headers.get("content-type") || "").toLowerCase();
  if (!contentType.startsWith("application/json")) {
    return json({ ok: false, error: "json_required" }, 415);
  }

  const declared = Number(request.headers.get("content-length") || "0");
  if (Number.isFinite(declared) && declared > MAX_BODY_BYTES) {
    return json({ ok: false, error: "payload_too_large" }, 413);
  }
  const raw = await readBodyLimited(request, MAX_BODY_BYTES);
  if (raw === null) return json({ ok: false, error: "payload_too_large" }, 413);
  if (raw === undefined) return json({ ok: false, error: "invalid_json" }, 400);
  let input;
  try {
    input = JSON.parse(raw);
  } catch {
    return json({ ok: false, error: "invalid_json" }, 400);
  }
  if (!input || typeof input !== "object" || Array.isArray(input)) {
    return json({ ok: false, error: "invalid_request" }, 400);
  }

  let form;
  if (kind === "exchange") {
    const code = printable(input.code, 512);
    const verifier = typeof input.code_verifier === "string" ? input.code_verifier : "";
    if (!code || !/^[A-Za-z0-9._~-]{43,128}$/.test(verifier)) {
      return json({ ok: false, error: "invalid_request" }, 400);
    }
    if (input.redirect_uri !== REDIRECT_URI) {
      return json({ ok: false, error: "redirect_uri_mismatch" }, 400);
    }
    form = new URLSearchParams({
      client_id: clientId,
      client_secret: clientSecret,
      code,
      redirect_uri: REDIRECT_URI,
      code_verifier: verifier,
    });
  } else {
    const refreshToken = printable(input.refresh_token, 1024);
    if (!refreshToken) return json({ ok: false, error: "invalid_request" }, 400);
    form = new URLSearchParams({
      client_id: clientId,
      client_secret: clientSecret,
      grant_type: "refresh_token",
      refresh_token: refreshToken,
    });
  }

  let upstream;
  try {
    upstream = await fetch(TOKEN_URL, {
      method: "POST",
      headers: {
        Accept: "application/json",
        "Content-Type": "application/x-www-form-urlencoded",
        "User-Agent": "MirrorHub-Feedback-Relay",
      },
      body: form.toString(),
      redirect: "error",
      signal: AbortSignal.timeout(10_000),
    });
  } catch {
    return json({ ok: false, error: "upstream_unreachable" }, 503);
  }

  let body = null;
  try {
    body = await upstream.json();
  } catch {
    body = null;
  }
  if (!body || typeof body !== "object") {
    return json({ ok: false, error: "upstream_error" }, 502);
  }
  if (typeof body.error === "string" && body.error) {
    const mapped = mapGitHubError(body.error);
    return json({ ok: false, error: mapped.error }, mapped.status);
  }
  if (!upstream.ok) return json({ ok: false, error: "upstream_error" }, 502);
  const accessToken = typeof body.access_token === "string" ? body.access_token : "";
  if (!accessToken || accessToken.length > 1024) {
    return json({ ok: false, error: "upstream_error" }, 502);
  }
  const payload = {
    ok: true,
    access_token: accessToken,
    token_type: typeof body.token_type === "string" ? body.token_type.slice(0, 32) : "bearer",
    scope: typeof body.scope === "string" ? body.scope.slice(0, 512) : "",
  };
  if (typeof body.refresh_token === "string" && body.refresh_token && body.refresh_token.length <= 1024) {
    payload.refresh_token = body.refresh_token;
  }
  const expiresIn = positiveInt(body.expires_in);
  if (expiresIn) payload.expires_in = expiresIn;
  const refreshExpiresIn = positiveInt(body.refresh_token_expires_in);
  if (refreshExpiresIn) payload.refresh_token_expires_in = refreshExpiresIn;
  return json(payload, 200, { "Cache-Control": "no-store", Pragma: "no-cache" });
}

/** 流式读取请求体，超过上限立即返回 null，避免无 Content-Length 的超大请求占满内存。 */
async function readBodyLimited(request, maxBytes) {
  if (!request.body || typeof request.body.getReader !== "function") {
    try {
      const text = await request.text();
      return new TextEncoder().encode(text).length > maxBytes ? null : text;
    } catch {
      return undefined;
    }
  }
  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value) continue;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel().catch(() => {});
        return null;
      }
      chunks.push(value);
    }
  } catch {
    return undefined;
  }
  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(merged);
  } catch {
    return undefined;
  }
}

function printable(value, maxLength) {
  if (typeof value !== "string") return "";
  if (!value || value.length > maxLength) return "";
  if (!/^[\x21-\x7E]+$/.test(value)) return "";
  return value;
}

function positiveInt(value) {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 && n <= 10 * 365 * 24 * 3600 ? Math.floor(n) : null;
}

function mapGitHubError(error) {
  switch (error) {
    case "bad_verification_code":
    case "bad_refresh_token":
    case "invalid_grant":
      return { status: 400, error: "invalid_grant" };
    case "incorrect_client_credentials":
      return { status: 503, error: "oauth_not_configured" };
    case "redirect_uri_mismatch":
      return { status: 400, error: "redirect_uri_mismatch" };
    case "rate_limited":
      return { status: 429, error: "upstream_rate_limited" };
    default:
      return { status: 502, error: "upstream_error" };
  }
}

function createRateLimiter(limit, windowMs) {
  const buckets = new Map();
  return {
    async limit({ key }) {
      const now = Date.now();
      const start = now - (now % windowMs);
      if (buckets.size > 2000) {
        for (const [bucketKey, bucket] of buckets) {
          if (bucket.start !== start) buckets.delete(bucketKey);
        }
      }
      const current = buckets.get(key);
      if (!current || current.start !== start) {
        buckets.set(key, { start, count: 1 });
        return { success: true };
      }
      current.count += 1;
      return { success: current.count <= limit };
    },
  };
}

function json(value, status = 200, headers = {}) {
  return new Response(JSON.stringify(value), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      ...headers,
    },
  });
}
