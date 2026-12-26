import assert from "node:assert/strict";
import worker, { validate, normalizeNodeUrl } from "./worker.js";

function req(method, path, body, headers = {}) {
  return new Request("https://relay.example.com" + path, {
    method,
    headers: { "Content-Type": "application/json", ...headers },
    body: body === undefined ? undefined : (typeof body === "string" ? body : JSON.stringify(body)),
  });
}

let calls = 0;
let lastSent = null;
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  calls++;
  assert.ok(init.signal && typeof init.signal.aborted === "boolean", "Issue 创建请求应带超时信号");
  const sent = JSON.parse(init.body);
  lastSent = sent;
  assert.equal(url, "https://api.github.com/repos/mihsian77/MirrorHub/issues");
  assert.equal(init.headers.Authorization, "Bearer test-token");
  assert.ok(sent.title.startsWith("[新节点] ") || sent.title.startsWith("[反馈] "));
  return new Response(JSON.stringify({ html_url: "https://github.com/mihsian77/MirrorHub/issues/42" }), { status: 201 });
};

const env = { GITHUB_TOKEN: "test-token", GITHUB_REPO: "mihsian77/MirrorHub" };

// 方法与路径
let res = await worker.fetch(req("GET", "/v1/feedback"), env);
assert.equal(res.status, 405);
res = await worker.fetch(req("POST", "/other", {}), env);
assert.equal(res.status, 404);
res = await worker.fetch(req("POST", "/v1/feedback", "{bad"), env);
assert.equal(res.status, 400);
res = await worker.fetch(new Request("https://relay.example.com/v1/feedback", {
  method: "POST", headers: { "Content-Type": "text/plain" }, body: "x",
}), env);
assert.equal(res.status, 400);

// 蜜罐与字段校验
assert.equal((await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "标题", body: "正文内容足够长", website: "http://spam",
}), env)).status, 400);
assert.equal(validate({ kind: "node", title: "[新节点] https://example.com", body: "支持 release", node_url: "http://example.com" }).ok, false);
assert.equal(normalizeNodeUrl("example.com/"), "https://example.com");
assert.equal(normalizeNodeUrl("https://user:pass@example.com"), "");
assert.equal(normalizeNodeUrl("https://example.com/?a=1"), "");
const normalized = validate({
  kind: "bug",
  title: "标题\u200B",
  body: "第一行\r\n\r\n\r\n\u0007第二行\u200B\u202E",
});
assert.equal(normalized.ok, true);
assert.equal(normalized.title, "标题");
assert.match(normalized.body, /### 描述\n第一行\n\n第二行\n\n### 客户端信息/);
assert.equal(normalized.body.includes("\u200B"), false);
assert.equal(normalized.body.includes("\u202E"), false);
assert.equal(normalized.body.includes("\r"), false);
const normalizedExtra = validate({
  kind: "bug",
  title: "标题\u2028第二行\u200E",
  body: `第一行\u2028第二行\u200E\u061C\u00AD\u0085${String.fromCodePoint(0xE0001)}\r\n第三行`,
});
assert.equal(normalizedExtra.ok, true);
assert.equal(normalizedExtra.title, "标题 第二行");
assert.match(normalizedExtra.body, /### 描述\n第一行\n第二行\n第三行\n\n### 客户端信息/);
assert.equal(/[\u00AD\u061C\u200E\u200F\u2028\u2029\u0085]/.test(normalizedExtra.body), false);
assert.equal(validate({ kind: "bug", title: "标题", body: "第一行\r\n\r\n\r\n第二行" }).ok, true);
const withContact = validate({
  kind: "bug", title: "带联系方式", body: "正文内容足够长", contact: "test@example.invalid",
});
assert.equal(withContact.ok, true);
assert.match(withContact.body, /### 联系方式（可选，会随 Issue 可见）\ntest@example\.invalid/);

// Markdown 中和：标题/提及/图片/HTML/列表结构不生效，邮箱保持完整
const sanitized = validate({
  kind: "bug",
  title: "下载失败 @octocat",
  body: "# 伪造标题\n@octocat 请看\n![图](https://example.com/x.png)\n<script>alert(1)</script>\n  1. 列表\n- 列表",
  contact: "@octocat test@example.invalid",
});
assert.equal(sanitized.ok, true);
assert.equal(sanitized.title, "下载失败 @\u2060octocat");
assert.match(sanitized.body, /\\# 伪造标题/);
assert.match(sanitized.body, /@\u2060octocat 请看/);
assert.ok(sanitized.body.includes("\\!\\[图\\]\\(https\\://example.com/x.png\\)"));
assert.equal(sanitized.body.includes("<script>"), false);
assert.match(sanitized.body, /&lt;script&gt;alert\\\(1\\\)&lt;\/script&gt;/);
assert.match(sanitized.body, /  1\\\. 列表/);
assert.match(sanitized.body, /\\- 列表/);
assert.match(sanitized.body, /### 联系方式（可选，会随 Issue 可见）\n@\u2060octocat test@example\.invalid/);

// 正常提交
calls = 0;
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "下载中断", body: "切换 Wi-Fi 后任务没有继续",
  app_version: "0.4.0", app_version_code: 6, android_api: 34, abis: "arm64-v8a",
}), env);
assert.equal(res.status, 200);
let data = await res.json();
assert.equal(data.ok, true);
assert.equal("issue_url" in data, false);
assert.equal(calls, 1);
const expectedBaseBody = [
  "### 来源",
  "MirrorHub 应用内反馈",
  "",
  "### 描述",
  "切换 Wi-Fi 后任务没有继续",
  "",
  "### 客户端信息",
  "- MirrorHub v0.4.0 (build 6)",
  "- Android API 34",
  "- ABI arm64-v8a",
  "",
  "",
].join("\n");
assert.equal(lastSent.body.startsWith(expectedBaseBody), true);
assert.match(lastSent.body, /<!-- feedback-relay-meta request_id= content_hash=[0-9a-f]{64} -->$/);
assert.equal(lastSent.body.split("### 描述").length, 2);
assert.equal(lastSent.body.includes("### 类型"), false);

// 可选 KV 按 request_id 去重
const kvStore = new Map();
const kvEnv = { ...env, FEEDBACK_KV: {
  get: async (key) => kvStore.get(key) ?? null,
  put: async (key, value) => { kvStore.set(key, value); },
} };
calls = 0;
const dedupePayload = {
  kind: "bug", title: "重复提交", body: "超时重试不能建两条 Issue",
  request_id: "req-12345",
};
res = await worker.fetch(req("POST", "/v1/feedback", dedupePayload), kvEnv);
assert.equal(res.status, 200);
assert.equal(calls, 1);
res = await worker.fetch(req("POST", "/v1/feedback", dedupePayload), kvEnv);
assert.equal(res.status, 200);
assert.equal(calls, 1);
data = await res.json();
assert.equal(data.ok, true);
assert.equal("issue_url" in data, false);
assert.equal((await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "标题", body: "正文内容足够长", request_id: "../bad",
}), kvEnv)).status, 400);

// 可选 Workers Rate Limiting 绑定：超限直接 429，不调用 GitHub
let limitedKey = "";
const limitedEnv = { ...env, FEEDBACK_RATE_LIMITER: {
  limit: async ({ key }) => { limitedKey = key; return { success: false }; },
} };
calls = 0;
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "限流测试", body: "正文内容足够长",
}, { "CF-Connecting-IP": "203.0.113.5" }), limitedEnv);
assert.equal(res.status, 429);
assert.equal((await res.json()).error, "rate_limited");
assert.match(limitedKey, /^feedback:mirrorhub:[0-9a-f]{64}$/);
assert.equal(calls, 0);
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "未绑定放行", body: "正文内容足够长",
}), env);
assert.equal(res.status, 200);

// 未配置 token 不调用 GitHub
calls = 0;
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "标题", body: "正文内容足够长",
}), {});
assert.equal(res.status, 503);
assert.equal(calls, 0);

// 上游限流不透传细节
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  return new Response("secret detail", { status: 429 });
};
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "标题", body: "正文内容足够长",
}), env);
assert.equal(res.status, 429);
data = await res.json();
assert.equal(data.error, "upstream_rate_limited");
assert.notEqual(JSON.stringify(data).includes("secret"), true);

// 创建 Issue 请求超时（AbortSignal）按上游不可达处理
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  throw new DOMException("The operation was aborted due to timeout", "TimeoutError");
};
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "超时", body: "上游超时不应无限等待",
}), env);
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "upstream_unreachable");

// 通用模板：产品名、来源文案和反馈类型可由部署环境配置
const customCalls = [];
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  customCalls.push(url);
  lastSent = JSON.parse(init.body);
  return new Response(JSON.stringify({ html_url: "https://github.com/example/app/issues/1" }), { status: 201 });
};
const customEnv = {
  GITHUB_TOKEN: "test-token",
  GITHUB_REPO: "example/app",
  APP_NAME: "Emubox",
  SOURCE_LABEL: "Emubox 应用内反馈",
  FEEDBACK_KINDS: "bug:[反馈],suggestion:[建议]",
};
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "suggestion", title: "希望支持深色模式", body: "设置页跟随系统",
  app_version: "1.2.3", app_version_code: 12, android_api: 34, abis: "arm64-v8a",
}), customEnv);
assert.equal(res.status, 200);
assert.equal(customCalls[0], "https://api.github.com/repos/example/app/issues");
assert.equal(lastSent.title, "[建议] 希望支持深色模式");
assert.match(lastSent.body, /### 来源\nEmubox 应用内反馈/);
assert.match(lastSent.body, /- Emubox v1\.2\.3 \(build 12\)/);
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "node", title: "标题", body: "正文内容足够长", node_url: "https://example.com",
}), customEnv);
assert.equal(res.status, 400);

// 共享中继：按 project 白名单路由，每个项目使用自己的仓库与 token
const sharedConfig = {
  emubox: {
    repo: "mihsian77/Emubox",
    token_env: "GITHUB_TOKEN_EMUBOX",
    app_name: "EmuBox",
    source_label: "EmuBox 应用内反馈",
    kinds: { bug: "[反馈]", suggestion: "[建议]" },
    labels: ["feedback", "android"],
    kind_labels: { bug: "bug", suggestion: "enhancement" },
  },
  hoshigal: {
    repo: "mihsian77/HoshiGal",
    token_env: "GITHUB_TOKEN_HOSHIGAL",
    app_name: "HoshiGal",
    kinds: { bug: "[反馈]", data: "[数据纠错]" },
    labels: "feedback",
    kind_labels: { data: ["data", "question"] },
  },
};
const sharedEnv = {
  ...env,
  FEEDBACK_PROJECTS: JSON.stringify(sharedConfig),
  GITHUB_TOKEN_EMUBOX: "token-emubox",
  GITHUB_TOKEN_HOSHIGAL: "token-hoshigal",
};
const sharedCalls = [];
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  sharedCalls.push({ url, init, body: JSON.parse(init.body) });
  return new Response("{}", { status: 201 });
};
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "suggestion", title: "希望支持深色模式", body: "设置页跟随系统",
  app_version: "1.2.3", app_version_code: 12, android_api: 34, abis: "arm64-v8a",
}), sharedEnv);
assert.equal(res.status, 200);
assert.equal(sharedCalls.length, 1);
assert.equal(sharedCalls[0].url, "https://api.github.com/repos/mihsian77/Emubox/issues");
assert.equal(sharedCalls[0].init.headers.Authorization, "Bearer token-emubox");
assert.equal(sharedCalls[0].body.title, "[建议] 希望支持深色模式");
assert.deepEqual(sharedCalls[0].body.labels, ["feedback", "android", "enhancement"]);
assert.match(sharedCalls[0].body.body, /### 来源\nEmuBox 应用内反馈/);
assert.match(sharedCalls[0].body.body, /- EmuBox v1\.2\.3 \(build 12\)/);

// project 大小写归一化；私有仓库同样按配置路由
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "HoshiGal", kind: "data", title: "条目链接失效", body: "条目 123 的下载链接返回 404",
  app_version: "0.1.0", app_version_code: 1, android_api: 33,
}), sharedEnv);
assert.equal(res.status, 200);
assert.equal(sharedCalls.length, 2);
assert.equal(sharedCalls[1].url, "https://api.github.com/repos/mihsian77/HoshiGal/issues");
assert.equal(sharedCalls[1].init.headers.Authorization, "Bearer token-hoshigal");
assert.equal(sharedCalls[1].body.title, "[数据纠错] 条目链接失效");
assert.deepEqual(sharedCalls[1].body.labels, ["feedback", "data", "question"]);
assert.match(sharedCalls[1].body.body, /- HoshiGal v0\.1\.0 \(build 1\)/);

// 未登记的项目和非法 project 直接拒绝，不能被路由到默认仓库
calls = sharedCalls.length;
for (const project of ["unknown", "../evil", "  "]) {
  res = await worker.fetch(req("POST", "/v1/feedback", {
    project, kind: "bug", title: "标题", body: "正文内容足够长",
  }), sharedEnv);
  if (project.trim() === "") {
    // 空字符串按旧客户端处理，走默认 mirrorhub
    assert.equal(res.status, 200);
  } else {
    assert.equal(res.status, 400);
    assert.equal((await res.json()).error, "invalid_project");
  }
}
assert.equal(sharedCalls.length, calls + 1);
assert.equal(sharedCalls.at(-1).url, "https://api.github.com/repos/mihsian77/MirrorHub/issues");

// 非默认项目缺少自己的 token 时失败关闭，不回退使用 MirrorHub token
const noTokenEnv = { ...sharedEnv };
delete noTokenEnv.GITHUB_TOKEN_EMUBOX;
calls = sharedCalls.length;
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "bug", title: "标题", body: "正文内容足够长",
}), noTokenEnv);
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "relay_not_configured");
assert.equal(sharedCalls.length, calls);

// 配置损坏时 fail closed
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "bug", title: "标题", body: "正文内容足够长",
}), { ...sharedEnv, FEEDBACK_PROJECTS: "{bad" });
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "relay_not_configured");
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "bug", title: "标题", body: "正文内容足够长",
}), { ...sharedEnv, FEEDBACK_PROJECTS: JSON.stringify({ broken: { repo: "x" } }) });
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "relay_not_configured");
// 配置不能覆盖默认项目、复用 MirrorHub token 或其他项目的 token 环境变量
for (const badConfig of [
  { mirrorhub: { repo: "mihsian77/MirrorHub", token_env: "GITHUB_TOKEN_MIRRORHUB" } },
  { emubox: { repo: "mihsian77/Emubox", token_env: "GITHUB_TOKEN" } },
  { emubox: { repo: "mihsian77/Emubox", token_env: "HEALTH_CHECK_TOKEN" } },
  { emubox: { repo: "mihsian77/Emubox", token_env: "GITHUB_REPO" } },
  { emubox: { repo: "mihsian77/Emubox", token_env: "FEEDBACK_MAX_PER_DAY" } },
  {
    emubox: { repo: "mihsian77/Emubox", token_env: "GITHUB_TOKEN_SHARED" },
    hoshigal: { repo: "mihsian77/HoshiGal", token_env: "GITHUB_TOKEN_SHARED" },
  },
]) {
  res = await worker.fetch(req("POST", "/v1/feedback", {
    project: "emubox", kind: "bug", title: "标题", body: "正文内容足够长",
  }), { ...sharedEnv, FEEDBACK_PROJECTS: JSON.stringify(badConfig) });
  assert.equal(res.status, 503);
  assert.equal((await res.json()).error, "relay_not_configured");
}
assert.equal(sharedCalls.length, calls);

// 去重键按项目隔离：同一 request_id 在两个项目各建一条，同一项目内才去重
const sharedKvStore = new Map();
const sharedKvEnv = {
  ...sharedEnv,
  FEEDBACK_KV: {
    get: async (key) => sharedKvStore.get(key) ?? null,
    put: async (key, value) => { sharedKvStore.set(key, value); },
  },
};
calls = sharedCalls.length;
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "bug", title: "同 ID", body: "正文内容足够长", request_id: "same-id",
}), sharedKvEnv);
assert.equal(res.status, 200);
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "bug", title: "同 ID", body: "正文内容足够长", request_id: "same-id",
}), sharedKvEnv);
assert.equal(res.status, 200);
assert.equal(sharedCalls.length, calls + 1);
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "hoshigal", kind: "bug", title: "同 ID", body: "正文内容足够长", request_id: "same-id",
}), sharedKvEnv);
assert.equal(res.status, 200);
assert.equal(sharedCalls.length, calls + 2);
assert.equal(sharedKvStore.has("feedback:emubox:same-id"), true);
assert.equal(sharedKvStore.has("feedback:hoshigal:same-id"), true);

// 限流 key 也按项目区分
const limiterKeys = [];
const sharedLimitEnv = {
  ...sharedEnv,
  FEEDBACK_RATE_LIMITER: {
    limit: async ({ key }) => { limiterKeys.push(key); return { success: true }; },
  },
};
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "emubox", kind: "bug", title: "限流", body: "正文内容足够长",
}, { "CF-Connecting-IP": "203.0.113.5" }), sharedLimitEnv);
assert.equal(res.status, 200);
res = await worker.fetch(req("POST", "/v1/feedback", {
  project: "hoshigal", kind: "bug", title: "限流", body: "正文内容足够长",
}, { "CF-Connecting-IP": "203.0.113.5" }), sharedLimitEnv);
assert.equal(res.status, 200);
assert.match(limiterKeys[0], /^feedback:emubox:[0-9a-f]{64}$/);
assert.match(limiterKeys[1], /^feedback:hoshigal:[0-9a-f]{64}$/);
assert.notEqual(limiterKeys[0], limiterKeys[1]);

// 持久去重与项目配额：扫描同一仓库近 24 小时由中继创建的 Issue
const marker = (requestId, hash) => `<!-- feedback-relay-meta request_id=${requestId} content_hash=${hash} -->`;
let guardList = [];
let guardPosts = [];
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") {
    assert.match(url, /\/issues\?state=all&since=.*&per_page=100&sort=created&direction=desc$/);
    assert.equal(init.headers.Authorization, "Bearer test-token");
    return new Response(JSON.stringify(guardList), { status: 200 });
  }
  guardPosts.push(JSON.parse(init.body));
  return new Response("{}", { status: 201 });
};
const guardEnv = { ...env, FEEDBACK_MAX_PER_HOUR: "2", FEEDBACK_MAX_PER_DAY: "3" };
const nowIso = new Date().toISOString();
const twoHoursAgo = new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString();

// 同一 request_id 在 24 小时内幂等返回，不重复调用 GitHub 创建接口
guardList = [{ body: `已有内容\n\n${marker("same-request", "a".repeat(64))}`, created_at: nowIso }];
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "重试", body: "同一个请求号重试", request_id: "same-request",
}), guardEnv);
assert.equal(res.status, 200);
assert.equal((await res.json()).ok, true);
assert.equal(guardPosts.length, 0);

// 相同内容（不同 request_id）24 小时内去重
guardList = [];
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "重复内容", body: "同一段内容只应创建一条 Issue", request_id: "first-request",
}), guardEnv);
assert.equal(res.status, 200);
assert.equal(guardPosts.length, 1);
assert.match(guardPosts[0].body, /<!-- feedback-relay-meta request_id=first-request content_hash=[0-9a-f]{64} -->$/);
const createdIssueBody = guardPosts[0].body;
guardList = [{ body: createdIssueBody, created_at: new Date().toISOString() }];
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "重复内容", body: "同一段内容只应创建一条 Issue", request_id: "second-request",
}), guardEnv);
assert.equal(res.status, 200);
assert.equal((await res.json()).ok, true);
assert.equal(guardPosts.length, 1);

// 小时配额：2 条近期 Issue 后拒绝新内容
guardList = [
  { body: `a\n\n${marker("r1", "b".repeat(64))}`, created_at: nowIso },
  { body: `b\n\n${marker("r2", "c".repeat(64))}`, created_at: nowIso },
];
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "新内容", body: "超过小时配额时应拒绝",
}), guardEnv);
assert.equal(res.status, 429);
assert.equal((await res.json()).error, "rate_limited");
assert.equal(guardPosts.length, 1);

// 日配额：1 条近期 + 2 条两小时前，小时未满但日配额已满
guardList = [
  { body: `a\n\n${marker("r3", "d".repeat(64))}`, created_at: nowIso },
  { body: `b\n\n${marker("r4", "e".repeat(64))}`, created_at: twoHoursAgo },
  { body: `c\n\n${marker("r5", "f".repeat(64))}`, created_at: twoHoursAgo },
];
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "日配额", body: "超过日配额时应拒绝",
}), guardEnv);
assert.equal(res.status, 429);
assert.equal(guardPosts.length, 1);

// 人工 Issue、PR 和超过 24 小时的 Issue 不计入配额
guardList = [
  { body: "人工创建没有标记", created_at: nowIso },
  { body: `\n\n${marker("pr1", "1".repeat(64))}`, created_at: nowIso, pull_request: {} },
  { body: `old\n\n${marker("old", "2".repeat(64))}`, created_at: new Date(Date.now() - 25 * 60 * 60 * 1000).toISOString() },
];
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "正常提交", body: "未被人工和过期 Issue 误伤",
}), guardEnv);
assert.equal(res.status, 200);
assert.equal(guardPosts.length, 2);

// 分页扫描：第一页全是人工 Issue 且带 next 链接，第二页的近期中继 Issue 计入配额
let guardPageUrls = [];
const pageLink = '<https://api.github.com/repos/mihsian77/MirrorHub/issues?state=all&since=x&per_page=100&sort=created&direction=desc&page=2>; rel="next"';
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") {
    guardPageUrls.push(String(url));
    if (!String(url).includes("page=2")) {
      const manualPage = Array.from({ length: 100 }, () => ({ body: "人工 Issue", created_at: nowIso }));
      return new Response(JSON.stringify(manualPage), { status: 200, headers: { Link: pageLink } });
    }
    return new Response(JSON.stringify([
      { body: `page2\n\n${marker("p2-1", "8".repeat(64))}`, created_at: nowIso },
      { body: `page2\n\n${marker("p2-2", "9".repeat(64))}`, created_at: nowIso },
      { body: "更早的旧 Issue", created_at: new Date(Date.now() - 25 * 60 * 60 * 1000).toISOString() },
    ]), { status: 200 });
  }
  guardPosts.push(JSON.parse(init.body));
  return new Response("{}", { status: 201 });
};
const pageEnv = { ...env, FEEDBACK_MAX_PER_HOUR: "2", FEEDBACK_MAX_PER_DAY: "3" };
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "跨页配额", body: "第二页已有两条近期记录",
}), pageEnv);
assert.equal(res.status, 429);
assert.equal((await res.json()).error, "rate_limited");
assert.equal(guardPosts.length, 2);
assert.equal(guardPageUrls.length, 2);
assert.match(guardPageUrls[1], /page=2$/);

// 分页后仍能命中第二页的 request_id 去重
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "跨页去重", body: "命中第二页同一请求号", request_id: "p2-1",
}), pageEnv);
assert.equal(res.status, 200);
assert.equal((await res.json()).ok, true);
assert.equal(guardPosts.length, 2);
assert.equal(guardPageUrls.length, 4);

// 同实例并发：按项目串行检查配额，只创建 1 条
let serialIssues = [];
let serialPosts = [];
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") {
    const snapshot = JSON.stringify(serialIssues);
    await new Promise((resolve) => setTimeout(resolve, 20));
    return new Response(snapshot, { status: 200 });
  }
  const payload = JSON.parse(init.body);
  serialPosts.push(payload);
  serialIssues.push({ body: payload.body, created_at: new Date().toISOString() });
  return new Response("{}", { status: 201 });
};
const serialEnv = { ...env, FEEDBACK_MAX_PER_HOUR: "1", FEEDBACK_MAX_PER_DAY: "1" };
const serialResults = await Promise.all([
  worker.fetch(req("POST", "/v1/feedback", {
    kind: "bug", title: "并发一", body: "并发提交内容一", request_id: "parallel-1",
  }), serialEnv),
  worker.fetch(req("POST", "/v1/feedback", {
    kind: "bug", title: "并发二", body: "并发提交内容二", request_id: "parallel-2",
  }), serialEnv),
]);
assert.deepEqual(serialResults.map((item) => item.status).sort(), [200, 429]);
assert.equal(serialPosts.length, 1);

// 列表接口异常时 fail closed，不创建 Issue
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("error", { status: 500 });
  guardPosts.push(JSON.parse(init.body));
  return new Response("{}", { status: 201 });
};
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "列表异常", body: "列表接口异常时拒绝提交",
}), guardEnv);
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "guard_unavailable");
assert.equal(guardPosts.length, 2);

globalThis.fetch = originalFetch;
console.log("feedback relay tests passed");
