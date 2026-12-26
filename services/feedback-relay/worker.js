// 反馈中继：校验客户端提交，按项目白名单使用对应仓库的 token 创建 Issue。
// 不记录请求来源，不把 GitHub 原始错误透传给客户端。

const MAX_BODY_BYTES = 64 * 1024;
const MAX_TITLE = 120;
const MAX_ISSUE_BODY = 12000;
const MAX_URL = 300;
const MAX_CONTACT = 120;
const DEFAULT_PROJECT_ID = "mirrorhub";
const GUARD_HOUR_MS = 60 * 60 * 1000;
const GUARD_DAY_MS = 24 * GUARD_HOUR_MS;
const GUARD_LIST_LIMIT = 100;
const GUARD_MAX_PAGES = 10;
const GUARD_TIMEOUT_MS = 8000;
const ISSUE_CREATE_TIMEOUT_MS = 8000;
const DEFAULT_MAX_PER_HOUR = 10;
const DEFAULT_MAX_PER_DAY = 30;
const ISSUE_MARKER_PATTERN = /<!-- feedback-relay-meta request_id=([A-Za-z0-9._-]*) content_hash=([0-9a-f]{64}) -->\s*$/;
const PROJECT_ID_PATTERN = /^[a-z0-9][a-z0-9_-]{0,31}$/;
const ENV_NAME_PATTERN = /^[A-Z][A-Z0-9_]{0,63}$/;
const REPO_PATTERN = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
const RESERVED_TOKEN_ENVS = new Set([
  "GITHUB_TOKEN",
  "GITHUB_REPO",
  "GITHUB_BRANCH",
  "ISSUE_LABELS",
  "APP_NAME",
  "SOURCE_LABEL",
  "FEEDBACK_KINDS",
  "FEEDBACK_PROJECTS",
  "FEEDBACK_EXPECTED_PROJECTS",
  "FEEDBACK_RATE_LIMITER",
  "FEEDBACK_KV",
  "FEEDBACK_MAX_PER_HOUR",
  "FEEDBACK_MAX_PER_DAY",
  "HEALTH_CHECK_TOKEN",
]);

function relayConfig(env = {}) {
  const appName = cleanLine(env.APP_NAME, 40) || "MirrorHub";
  const sourceLabel = cleanLine(env.SOURCE_LABEL, 80) || `${appName} 应用内反馈`;
  const kinds = parseKindsString(env.FEEDBACK_KINDS);
  if (!Object.keys(kinds).length) {
    kinds.bug = "[反馈]";
    kinds.node = "[新节点]";
  }
  return {
    id: DEFAULT_PROJECT_ID,
    appName,
    sourceLabel,
    kinds,
    labels: parseLabels(env.ISSUE_LABELS),
    kindLabels: {},
  };
}

function legacyProject(env = {}) {
  const config = relayConfig(env);
  const rawRepo = (env.GITHUB_REPO || "mihsian77/MirrorHub").trim();
  return {
    ...config,
    repo: isValidRepo(rawRepo) ? rawRepo : "",
    tokenEnv: "GITHUB_TOKEN",
    legacy: true,
  };
}

function loadProjects(env = {}) {
  const projects = new Map();
  projects.set(DEFAULT_PROJECT_ID, legacyProject(env));
  const raw = env.FEEDBACK_PROJECTS;
  if (raw === undefined || raw === null || (typeof raw === "string" && raw.trim() === "")) {
    return { projects, error: null };
  }
  let parsed;
  if (typeof raw === "string") {
    try {
      parsed = JSON.parse(raw);
    } catch {
      return { projects, error: "invalid_projects_config" };
    }
  } else {
    parsed = raw;
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
    return { projects, error: "invalid_projects_config" };
  }
  const seen = new Set();
  const usedTokenEnvs = new Set(["GITHUB_TOKEN"]);
  for (const [rawId, cfg] of Object.entries(parsed)) {
    const id = rawId.trim().toLowerCase();
    if (!PROJECT_ID_PATTERN.test(id) || id === DEFAULT_PROJECT_ID || seen.has(id)) {
      return { projects, error: "invalid_projects_config" };
    }
    seen.add(id);
    if (!cfg || typeof cfg !== "object" || Array.isArray(cfg)) {
      return { projects, error: "invalid_projects_config" };
    }
    const repo = typeof cfg.repo === "string" ? cfg.repo.trim() : "";
    if (!isValidRepo(repo)) {
      return { projects, error: "invalid_projects_config" };
    }
    const tokenEnv = typeof cfg.token_env === "string" ? cfg.token_env.trim() : "";
    if (!ENV_NAME_PATTERN.test(tokenEnv) || usedTokenEnvs.has(tokenEnv) || RESERVED_TOKEN_ENVS.has(tokenEnv) || tokenEnv.startsWith("FEEDBACK_")) {
      return { projects, error: "invalid_projects_config" };
    }
    usedTokenEnvs.add(tokenEnv);
    const appName = cleanLine(cfg.app_name, 40) || id;
    const sourceLabel = cleanLine(cfg.source_label, 80) || `${appName} 应用内反馈`;
    let kinds;
    if (cfg.kinds === undefined) {
      kinds = { bug: "[反馈]", node: "[新节点]" };
    } else {
      kinds = parseKinds(cfg.kinds);
      if (!Object.keys(kinds).length) {
        return { projects, error: "invalid_projects_config" };
      }
    }
    let labels = [];
    if (cfg.labels !== undefined) {
      if (typeof cfg.labels !== "string" && !Array.isArray(cfg.labels)) {
        return { projects, error: "invalid_projects_config" };
      }
      labels = parseLabels(cfg.labels);
    }
    const kindLabels = parseKindLabels(cfg.kind_labels);
    if (kindLabels === null) return { projects, error: "invalid_projects_config" };
    projects.set(id, {
      id,
      repo,
      tokenEnv,
      appName,
      sourceLabel,
      kinds,
      labels,
      kindLabels,
      legacy: false,
    });
  }
  return { projects, error: null };
}

function projectIdOf(data) {
  const raw = data.project;
  if (raw === undefined || raw === null) return DEFAULT_PROJECT_ID;
  if (typeof raw !== "string") return null;
  const id = raw.trim().toLowerCase();
  if (!id) return DEFAULT_PROJECT_ID;
  return PROJECT_ID_PATTERN.test(id) ? id : null;
}

function resolveToken(env, project) {
  const name = project && project.tokenEnv;
  if (!name || !ENV_NAME_PATTERN.test(name)) return "";
  const value = env ? env[name] : "";
  return typeof value === "string" ? value.trim() : "";
}

function isValidRepo(repo) {
  if (typeof repo !== "string" || !REPO_PATTERN.test(repo)) return false;
  const parts = repo.split("/");
  return parts.length === 2 && parts.every((part) => part && (part !== "." && part !== ".."));
}

function parseKinds(value) {
  if (typeof value === "string") return parseKindsString(value);
  const kinds = {};
  if (!value || typeof value !== "object" || Array.isArray(value)) return kinds;
  for (const [rawKey, rawPrefix] of Object.entries(value)) {
    const key = rawKey.trim().toLowerCase();
    const prefix = cleanLine(rawPrefix, 40);
    if (/^[a-z0-9_-]+$/.test(key) && prefix) kinds[key] = prefix;
  }
  return kinds;
}

function parseKindsString(value) {
  const kinds = {};
  if (typeof value !== "string") return kinds;
  for (const item of value.split(",")) {
    const idx = item.indexOf(":");
    if (idx <= 0) continue;
    const key = item.slice(0, idx).trim().toLowerCase();
    const prefix = cleanLine(item.slice(idx + 1), 40);
    if (/^[a-z0-9_-]+$/.test(key) && prefix) kinds[key] = prefix;
  }
  return kinds;
}

function parseLabels(value) {
  let items = [];
  if (typeof value === "string") items = value.split(",");
  else if (Array.isArray(value)) items = value;
  return items.map((item) => cleanLine(item, 40)).filter(Boolean).slice(0, 3);
}

function parseKindLabels(value) {
  if (value === undefined) return {};
  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  const result = {};
  for (const [rawKey, rawLabels] of Object.entries(value)) {
    const key = rawKey.trim().toLowerCase();
    if (!/^[a-z0-9_-]+$/.test(key)) return null;
    if (typeof rawLabels !== "string" && !Array.isArray(rawLabels)) return null;
    const labels = parseLabels(rawLabels);
    if (labels.length) result[key] = labels;
  }
  return result;
}

const HEALTH_TIMEOUT_MS = 8000;

/** 只读式写权限探针：用空标题 POST 预期触发 GitHub 422，确认 token 有效且有 Issues 写权限，不创建 Issue。 */
async function probeProjectWrite(project, token, fetchImpl) {
  if (!project.repo) return { project: project.id, ok: false, error: "repo_not_configured" };
  if (!token) return { project: project.id, ok: false, error: "token_missing" };
  const options = {
    method: "POST",
    headers: {
      Accept: "application/vnd.github+json",
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      "User-Agent": "Feedback-Relay-Health/1.0",
      "X-GitHub-Api-Version": "2022-11-28",
    },
    body: "{}",
  };
  if (typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function") {
    options.signal = AbortSignal.timeout(HEALTH_TIMEOUT_MS);
  }
  let upstream;
  try {
    upstream = await fetchImpl(`https://api.github.com/repos/${project.repo}/issues`, options);
  } catch {
    return { project: project.id, ok: false, error: "upstream_unreachable" };
  }
  if (upstream.status === 422) return { project: project.id, ok: true };
  if (upstream.status === 401) return { project: project.id, ok: false, error: "token_invalid" };
  if (upstream.status === 403 || upstream.status === 429) {
    return { project: project.id, ok: false, error: "upstream_forbidden_or_rate_limited" };
  }
  if (upstream.status === 404) return { project: project.id, ok: false, error: "repo_not_accessible" };
  return { project: project.id, ok: false, error: "unexpected_status" };
}

async function checkFeedbackHealth(env = {}, fetchImpl = fetch) {
  const loaded = loadProjects(env);
  if (loaded.error) return { status: 503, body: { ok: false, error: "relay_not_configured", projects: [] } };
  const expected = typeof env.FEEDBACK_EXPECTED_PROJECTS === "string"
    ? env.FEEDBACK_EXPECTED_PROJECTS.split(",").map((id) => id.trim().toLowerCase()).filter(Boolean)
    : [];
  const ordered = [...loaded.projects.values()].sort((a, b) => a.id.localeCompare(b.id));
  const probed = await Promise.all(
    ordered.map((project) => probeProjectWrite(project, resolveToken(env, project), fetchImpl)),
  );
  const missing = [...new Set(expected)]
    .filter((id) => !loaded.projects.has(id))
    .map((id) => ({ project: id, ok: false, error: "project_missing" }));
  const projects = [...probed, ...missing].sort((a, b) => a.project.localeCompare(b.project));
  const ok = projects.every((item) => item.ok);
  return { status: ok ? 200 : 503, body: { ok, projects } };
}

function positiveInt(value, fallback) {
  const parsed = Number(value);
  return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : fallback;
}

function guardLimits(env = {}) {
  return {
    maxHour: positiveInt(env.FEEDBACK_MAX_PER_HOUR, DEFAULT_MAX_PER_HOUR),
    maxDay: positiveInt(env.FEEDBACK_MAX_PER_DAY, DEFAULT_MAX_PER_DAY),
  };
}

function issueMarker(requestId, contentHash) {
  return `<!-- feedback-relay-meta request_id=${requestId} content_hash=${contentHash} -->`;
}

async function contentHashOf(title, body) {
  const digest = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(`${title}\n${body}`),
  );
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

function markerOf(body) {
  if (typeof body !== "string") return null;
  const matched = body.match(ISSUE_MARKER_PATTERN);
  return matched ? { requestId: matched[1], contentHash: matched[2] } : null;
}

const projectQueues = new Map();

/** 同一运行时实例内按项目串行执行“查重/配额检查 + 创建 Issue”，降低并发穿透；跨实例仍需平台限流兜底。 */
async function withProjectLock(projectId, task) {
  const previous = projectQueues.get(projectId) || Promise.resolve();
  let release;
  const current = new Promise((resolve) => { release = resolve; });
  const queued = previous.then(() => current);
  projectQueues.set(projectId, queued);
  await previous;
  try {
    return await task();
  } finally {
    release();
    if (projectQueues.get(projectId) === queued) projectQueues.delete(projectId);
  }
}

function nextPageUrl(linkHeader) {
  if (!linkHeader) return "";
  for (const part of String(linkHeader).split(",")) {
    const match = part.match(/<([^>]+)>\s*;\s*rel="?next"?/i);
    if (!match) continue;
    try {
      const url = new URL(match[1]);
      if (url.protocol === "https:" && url.hostname === "api.github.com") return url.toString();
    } catch {}
    return "invalid";
  }
  return "";
}

/**
 * 用 GitHub Issue 自身做持久去重与项目级配额：分页扫描近 24 小时由本中继创建的 Issue（带隐藏元数据标记）。
 * 列表接口不可用或超时返回 guard_unavailable，由调用方拒绝提交，避免上游异常时绕过防刷配额；
 * 同一实例内已串行化，跨实例并发仍可能略微超过配额，作为尽力而为的兜底。
 */
async function checkProjectGuard(project, token, requestId, contentHash, env = {}, fetchImpl = fetch) {
  const limits = guardLimits(env);
  const now = Date.now();
  const since = new Date(now - GUARD_DAY_MS).toISOString();
  const deadline = now + GUARD_TIMEOUT_MS;
  const seen = new Set();
  let nextUrl = `https://api.github.com/repos/${project.repo}/issues?state=all&since=${encodeURIComponent(since)}&per_page=${GUARD_LIST_LIMIT}&sort=created&direction=desc`;
  let hourCount = 0;
  let dayCount = 0;

  for (let page = 0; page < GUARD_MAX_PAGES && nextUrl; page += 1) {
    if (seen.has(nextUrl)) return { ok: false, error: "guard_unavailable" };
    seen.add(nextUrl);
    const remaining = deadline - Date.now();
    if (remaining <= 0) return { ok: false, error: "guard_unavailable" };
    const options = {
      method: "GET",
      headers: {
        Accept: "application/vnd.github+json",
        Authorization: `Bearer ${token}`,
        "User-Agent": "Feedback-Relay-Guard/1.0",
        "X-GitHub-Api-Version": "2022-11-28",
      },
    };
    if (typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function") {
      options.signal = AbortSignal.timeout(remaining);
    }
    let upstream;
    try {
      upstream = await fetchImpl(nextUrl, options);
    } catch {
      return { ok: false, error: "guard_unavailable" };
    }
    if (!upstream.ok) return { ok: false, error: "guard_unavailable" };
    let issues;
    try {
      issues = await upstream.json();
    } catch {
      return { ok: false, error: "guard_unavailable" };
    }
    if (!Array.isArray(issues)) return { ok: false, error: "guard_unavailable" };
    if (issues.length === 0) { nextUrl = ""; break; }

    let reachedOlder = false;
    for (const item of issues) {
      if (!item || typeof item !== "object") continue;
      const created = Date.parse(item.created_at || "");
      if (!Number.isFinite(created)) continue;
      if (created < now - GUARD_DAY_MS) {
        reachedOlder = true;
        continue;
      }
      if (item.pull_request) continue;
      const marker = markerOf(item.body);
      if (!marker) continue;
      dayCount += 1;
      if (created >= now - GUARD_HOUR_MS) hourCount += 1;
      if ((requestId && marker.requestId === requestId) || marker.contentHash === contentHash) {
        return { ok: true, duplicate: true };
      }
    }
    if (reachedOlder) { nextUrl = ""; break; }
    nextUrl = nextPageUrl(upstream.headers.get("link"));
    if (nextUrl === "invalid") return { ok: false, error: "guard_unavailable" };
  }
  if (nextUrl) return { ok: false, error: "rate_limited" };
  if (hourCount >= limits.maxHour || dayCount >= limits.maxDay) return { ok: false, error: "rate_limited" };
  return { ok: true };
}

export default {
  async fetch(request, env = {}) {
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

    const loaded = loadProjects(env);
    if (loaded.error) return json({ ok: false, error: "relay_not_configured" }, 503);
    const projectId = projectIdOf(data);
    if (!projectId) return json({ ok: false, error: "invalid_project" }, 400);
    const project = loaded.projects.get(projectId);
    if (!project) return json({ ok: false, error: "invalid_project" }, 400);
    if (await rateLimited(request, env, project.id)) return json({ ok: false, error: "rate_limited" }, 429);

    const checked = validate(data, project);
    if (!checked.ok) return json({ ok: false, error: checked.error }, 400);

    const token = resolveToken(env, project);
    if (!token || !project.repo) return json({ ok: false, error: "relay_not_configured" }, 503);

    const prefix = project.kinds[checked.kind] || "";
    const issueTitle = (prefix && !checked.title.startsWith(prefix) ? `${prefix} ${checked.title}` : checked.title).slice(0, 200);
    const contentHash = await contentHashOf(issueTitle, checked.body);
    const payloadLabels = [
      ...new Set([...project.labels, ...(project.kindLabels?.[checked.kind] || [])]),
    ].slice(0, 3);

    return withProjectLock(project.id, async () => {
      // 可选 KV 去重：客户端超时后换下一个中继重试时会带同一个 request_id，避免重复建 Issue
      const kv = env.FEEDBACK_KV;
      const cacheKey = checked.request_id ? `feedback:${project.id}:${checked.request_id}` : "";
      if (kv && cacheKey) {
        try {
          const existing = await kv.get(cacheKey);
          if (existing) return json({ ok: true }, 200);
        } catch {}
      }

      const guard = await checkProjectGuard(project, token, checked.request_id, contentHash, env);
      if (!guard.ok) return json({ ok: false, error: guard.error }, guard.error === "rate_limited" ? 429 : 503);
      if (guard.duplicate) return json({ ok: true }, 200);

      const payload = {
        title: issueTitle,
        body: `${checked.body}\n\n${issueMarker(checked.request_id, contentHash)}`,
      };
      if (payloadLabels.length) payload.labels = payloadLabels;

      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), ISSUE_CREATE_TIMEOUT_MS);
      let upstream;
      try {
        upstream = await fetch(`https://api.github.com/repos/${project.repo}/issues`, {
          method: "POST",
          headers: {
            Accept: "application/vnd.github+json",
            Authorization: `Bearer ${token}`,
            "Content-Type": "application/json",
            "User-Agent": "Feedback-Relay/1.0",
            "X-GitHub-Api-Version": "2022-11-28",
          },
          body: JSON.stringify(payload),
          signal: controller.signal,
        });
      } catch {
        return json({ ok: false, error: "upstream_unreachable" }, 503);
      } finally {
        clearTimeout(timer);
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
    });
  },
};

function neutralizeMentions(value) {
  const emails = [];
  const protectedValue = String(value).replace(
    /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g,
    (match) => `\u0000${emails.push(match) - 1}\u0000`,
  );
  return protectedValue
    .replace(/@(?=[A-Za-z0-9])/g, "@\u2060")
    .replace(/\u0000(\d+)\u0000/g, (_, index) => emails[Number(index)]);
}

/** 中和行内 Markdown 语法、HTML 与 @ 提醒，不处理行首块级标记。 */
function escapeMarkdownInline(value) {
  return neutralizeMentions(value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/([\\`*_{}\[\]()!|~:])/g, "\\$1");
}

/** 将多行用户输入转成 Markdown 纯文本：额外禁止标题、引用、列表等块级结构。 */
function escapeMarkdownText(value) {
  return escapeMarkdownInline(value)
    .split("\n")
    .map((line) => line
      .replace(/^([ \t]{0,3})([#>+=-])/, "$1\\$2")
      .replace(/^([ \t]{0,3})(\d+)([.)])/, "$1$2\\$3"))
    .join("\n");
}

function validate(data, config = relayConfig({})) {
  const kind = typeof data.kind === "string" ? data.kind.trim().toLowerCase() : "";
  if (!kind || !Object.prototype.hasOwnProperty.call(config.kinds, kind)) {
    return { ok: false, error: "invalid_kind" };
  }
  if (typeof data.website === "string" && data.website.trim() !== "") return { ok: false, error: "rejected" };
  const requestId = cleanLine(data.request_id, 80);
  if (requestId && !/^[A-Za-z0-9._-]+$/.test(requestId)) return { ok: false, error: "invalid_request_id" };
  const title = neutralizeMentions(cleanLine(data.title, MAX_TITLE));
  const body = normalizeBody(data.body);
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
    escapeMarkdownText(body),
  ];
  if (nodeUrl) lines.push("", "### 节点地址", escapeMarkdownText(nodeUrl));
  if (contact) lines.push("", "### 联系方式（可选，会随 Issue 可见）", escapeMarkdownText(contact));
  lines.push(
    "",
    "### 客户端信息",
    `- ${config.appName} v${escapeMarkdownInline(appVersion)} (build ${appVersionCode})`,
    `- Android API ${androidApi}`,
    `- ABI ${escapeMarkdownInline(abis || "unknown")}`,
  );
  const issueBody = lines.join("\n");
  if (issueBody.length > MAX_ISSUE_BODY) return { ok: false, error: "body_too_long" };
  return { ok: true, kind, title, body: issueBody, request_id: requestId };
}

function cleanLine(value, max) {
  if (typeof value !== "string") return "";
  return stripInvisibleChars(value).replace(/[\r\n\t\u2028\u2029]+/g, " ").trim().slice(0, max);
}

function stripInvisibleChars(value) {
  return value
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F-\u009F]/g, "")
    .replace(/[\u00AD\u061C\u200B-\u200D\u200E\u200F\u2060\u202A-\u202E\u2066-\u2069\uFEFF]/g, "")
    .replace(/[\u{E0000}-\u{E007F}]/gu, "");
}

function normalizeBody(value) {
  if (typeof value !== "string") return "";
  return stripInvisibleChars(value)
    .replace(/\r\n?/g, "\n")
    .replace(/[\u2028\u2029]/g, "\n")
    .replace(/[ \t]+\n/g, "\n")
    .replace(/\n{3,}/g, "\n\n")
    .trim();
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

async function rateLimited(request, env, projectId = DEFAULT_PROJECT_ID) {
  const limiter = env.FEEDBACK_RATE_LIMITER;
  if (!limiter || typeof limiter.limit !== "function") return false;
  try {
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(ip));
    const hex = Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
    const result = await limiter.limit({ key: `feedback:${projectId}:${hex}` });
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

export { validate, normalizeNodeUrl, relayConfig, loadProjects, checkFeedbackHealth };
