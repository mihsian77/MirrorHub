// MirrorHub 匿名反馈中继：校验客户端提交，使用仅 Issues 写权限的 token 创建仓库 Issue。
// 不记录请求来源，不把 GitHub 原始错误透传给客户端。

const MAX_BODY_BYTES = 64 * 1024;
const MAX_TITLE = 120;
const MAX_ISSUE_BODY = 6000;
const MAX_URL = 300;
const MAX_CONTACT = 120;

function relayConfig(env = {}) {
  const appName = cleanLine(env.APP_NAME, 40) || "MirrorHub";
  const sourceLabel = cleanLine(env.SOURCE_LABEL, 80) || `${appName} 应用内匿名提交`;
  const kinds = {};
  for (const item of String(env.FEEDBACK_KINDS || "").split(",")) {
    const idx = item.indexOf(":");
    if (idx <= 0) continue;
    const key = item.slice(0, idx).trim().toLowerCase();
    const prefix = cleanLine(item.slice(idx + 1), 40);
    if (/^[a-z0-9_-]+$/.test(key) && prefix) kinds[key] = prefix;
  }
  if (!Object.keys(kinds).length) {
    kinds.bug = "[反馈]";
    kinds.node = "[新节点]";
  }
  return { appName, sourceLabel, kinds };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname !== "/v1/feedback") return json({ ok: false, error: "not_found" }, 404);
    if (request.method !== "POST") return json({ ok: false, error: "method_not_allowed" }, 405, { Allow: "POST" });
    if (await rateLimited(request, env)) return json({ ok: false, error: "rate_limited" }, 429);
    const contentType = (request.headers.get("content-type") || "").toLowerCase();
    if (!contentType.startsWith("application/json")) return json({ ok: false, error: "json_required" }, 400);

    const raw = await readLimitedText(request, MAX_BODY_BYTES);
    if (raw === null) return json({ ok: false, error: "payload_too_large" }, 413);
    let data;
    try {
      data = JSON.parse(raw);
    } catch {
      return json({ ok: false, error: "invalid_json" }, 400);
    }
    if (!data || typeof data !== "object" || Array.isArray(data)) return json({ ok: false, error: "invalid_payload" }, 400);

    const config = relayConfig(env);
    const checked = validate(data, config);
    if (!checked.ok) return json({ ok: false, error: checked.error }, 400);

    const token = env.GITHUB_TOKEN;
    if (!token) return json({ ok: false, error: "relay_not_configured" }, 503);
    const repo = (env.GITHUB_REPO || "mihsian77/MirrorHub").trim();
    if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) return json({ ok: false, error: "relay_not_configured" }, 503);

    const labels = (env.ISSUE_LABELS || "")
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean)
      .slice(0, 3);

    const prefix = config.kinds[checked.kind] || "";
    const issueTitle = prefix && !checked.title.startsWith(prefix) ? `${prefix} ${checked.title}` : checked.title;
    const payload = {
      title: issueTitle.slice(0, 200),
      body: checked.body,
    };
    if (labels.length) payload.labels = labels;

    // 可选 KV 去重：客户端超时后换下一个中继重试时会带同一个 request_id，避免重复建 Issue
    const kv = env.FEEDBACK_KV;
    const cacheKey = checked.request_id ? `feedback:${checked.request_id}` : "";
    if (kv && cacheKey) {
      try {
        const existing = await kv.get(cacheKey);
        if (existing) return json({ ok: true }, 200);
      } catch {}
    }

    let upstream;
    try {
      upstream = await fetch(`https://api.github.com/repos/${repo}/issues`, {
        method: "POST",
        headers: {
          Accept: "application/vnd.github+json",
          Authorization: `Bearer ${token}`,
          "Content-Type": "application/json",
          "User-Agent": "Feedback-Relay/1.0",
          "X-GitHub-Api-Version": "2022-11-28",
        },
        body: JSON.stringify(payload),
      });
    } catch {
      return json({ ok: false, error: "upstream_unreachable" }, 503);
    }

    if (upstream.status === 403 || upstream.status === 429) {
      return json({ ok: false, error: "upstream_rate_limited" }, 429);
    }
    if (!upstream.ok) {
      // 只保留状态码，避免把上游响应细节或仓库信息透给客户端
      return json({ ok: false, error: "upstream_error" }, 502);
    }
    if (kv && cacheKey) {
      try { await kv.put(cacheKey, "ok", { expirationTtl: 86400 }); } catch {}
    }
    return json({ ok: true }, 200);
  },
};

function validate(data, config = relayConfig({})) {
  const kind = data.kind;
  if (typeof kind !== "string" || !Object.prototype.hasOwnProperty.call(config.kinds, kind)) {
    return { ok: false, error: "invalid_kind" };
  }
  if (typeof data.website === "string" && data.website.trim() !== "") return { ok: false, error: "rejected" };
  const requestId = cleanLine(data.request_id, 80);
  if (requestId && !/^[A-Za-z0-9._-]+$/.test(requestId)) return { ok: false, error: "invalid_request_id" };
  const title = cleanLine(data.title, MAX_TITLE);
  const body = typeof data.body === "string" ? data.body.trim() : "";
  if (!title) return { ok: false, error: "title_required" };
  if (body.length < 5) return { ok: false, error: "body_too_short" };
  if (body.length > 5000) return { ok: false, error: "body_too_long" };
  let nodeUrl = "";
  if (kind === "node") {
    nodeUrl = normalizeNodeUrl(data.node_url);
    if (!nodeUrl) return { ok: false, error: "invalid_node_url" };
  }
  const contact = cleanLine(data.contact, MAX_CONTACT);
  const appVersion = cleanLine(data.app_version, 40) || "unknown";
  const appVersionCode = Number.isSafeInteger(data.app_version_code) && data.app_version_code >= 0 ? data.app_version_code : 0;
  const androidApi = Number.isSafeInteger(data.android_api) && data.android_api >= 0 ? data.android_api : 0;
  const abis = cleanLine(data.abis, 80);

  const lines = [
    "### 来源",
    config.sourceLabel,
    "",
    "### 描述",
    body,
  ];
  if (nodeUrl) lines.push("", "### 节点地址", nodeUrl);
  if (contact) lines.push("", "### 联系方式（可选）", contact);
  lines.push(
    "",
    "### 客户端信息",
    `- ${config.appName} v${appVersion} (build ${appVersionCode})`,
    `- Android API ${androidApi}`,
    `- ABI ${abis || "unknown"}`,
  );
  const issueBody = lines.join("\n");
  if (issueBody.length > MAX_ISSUE_BODY) return { ok: false, error: "body_too_long" };
  return { ok: true, kind, title, body: issueBody, request_id: requestId };
}

function cleanLine(value, max) {
  if (typeof value !== "string") return "";
  return value.replace(/[\r\n\t]+/g, " ").trim().slice(0, max);
}

function normalizeNodeUrl(value) {
  if (typeof value !== "string") return "";
  let s = value.trim();
  if (!s || s.length > MAX_URL) return "";
  if (!/^https:\/\//i.test(s)) {
    if (s.includes("://")) return "";
    s = "https://" + s;
  }
  let u;
  try {
    u = new URL(s);
  } catch {
    return "";
  }
  if (u.protocol !== "https:" || !u.hostname || u.username || u.password || u.search || u.hash) return "";
  if (u.hostname.includes(" ") || u.hostname.startsWith(".") || u.hostname.endsWith(".")) return "";
  return s.replace(/\/+$/, "");
}

async function rateLimited(request, env) {
  const limiter = env.FEEDBACK_RATE_LIMITER;
  if (!limiter || typeof limiter.limit !== "function") return false;
  try {
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(ip));
    const hex = Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
    const result = await limiter.limit({ key: `feedback:${hex}` });
    return Boolean(result && result.success === false);
  } catch {
    // 限流绑定不可用时放行请求，由上游 GitHub 与部署侧规则兜底，避免误伤正常反馈
    return false;
  }
}

async function readLimitedText(request, limit) {
  const declared = Number(request.headers.get("content-length") || "0");
  if (Number.isFinite(declared) && declared > limit) return null;
  if (!request.body) return "";
  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > limit) {
      try { await reader.cancel(); } catch {}
      return null;
    }
    chunks.push(value);
  }
  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(merged);
}

function json(obj, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}

export { validate, normalizeNodeUrl, relayConfig };
