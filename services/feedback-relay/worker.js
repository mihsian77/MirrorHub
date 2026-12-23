// MirrorHub 匿名反馈中继：校验客户端提交，使用仅 Issues 写权限的 token 创建仓库 Issue。
// 不记录请求来源，不把 GitHub 原始错误透传给客户端。

const MAX_BODY_BYTES = 64 * 1024;
const MAX_TITLE = 120;
const MAX_ISSUE_BODY = 6000;
const MAX_URL = 300;
const MAX_CONTACT = 120;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname !== "/v1/feedback") return json({ ok: false, error: "not_found" }, 404);
    if (request.method !== "POST") return json({ ok: false, error: "method_not_allowed" }, 405, { Allow: "POST" });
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

    const checked = validate(data);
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

    const prefix = checked.kind === "node" ? "[新节点] " : "[反馈] ";
    const issueTitle = checked.title.startsWith(prefix) ? checked.title : prefix + checked.title;
    const payload = {
      title: issueTitle.slice(0, 200),
      body: checked.body,
    };
    if (labels.length) payload.labels = labels;

    let upstream;
    try {
      upstream = await fetch(`https://api.github.com/repos/${repo}/issues`, {
        method: "POST",
        headers: {
          Accept: "application/vnd.github+json",
          Authorization: `Bearer ${token}`,
          "Content-Type": "application/json",
          "User-Agent": "MirrorHub-Feedback-Relay",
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
    const created = await upstream.json().catch(() => null);
    const issueUrl = created && typeof created.html_url === "string" && created.html_url.startsWith("https://github.com/")
      ? created.html_url
      : null;
    return json({ ok: true, issue_url: issueUrl }, 200);
  },
};

function validate(data) {
  const kind = data.kind;
  if (kind !== "bug" && kind !== "node") return { ok: false, error: "invalid_kind" };
  if (typeof data.website === "string" && data.website.trim() !== "") return { ok: false, error: "rejected" };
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
    "MirrorHub 应用内匿名提交",
    "",
    "### 描述",
    body,
  ];
  if (nodeUrl) lines.push("", "### 节点地址", nodeUrl);
  if (contact) lines.push("", "### 联系方式（可选）", contact);
  lines.push(
    "",
    "### 客户端信息",
    `- MirrorHub v${appVersion} (build ${appVersionCode})`,
    `- Android API ${androidApi}`,
    `- ABI ${abis || "unknown"}`,
  );
  const issueBody = lines.join("\n");
  if (issueBody.length > MAX_ISSUE_BODY) return { ok: false, error: "body_too_long" };
  return { ok: true, kind, title, body: issueBody };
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

export { validate, normalizeNodeUrl };
