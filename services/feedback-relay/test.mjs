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
  calls++;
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
assert.equal(
  lastSent.body,
  [
    "### 来源",
    "MirrorHub 应用内匿名提交",
    "",
    "### 描述",
    "切换 Wi-Fi 后任务没有继续",
    "",
    "### 客户端信息",
    "- MirrorHub v0.4.0 (build 6)",
    "- Android API 34",
    "- ABI arm64-v8a",
  ].join("\n"),
);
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
assert.match(limitedKey, /^feedback:[0-9a-f]{64}$/);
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
globalThis.fetch = async () => new Response("secret detail", { status: 429 });
res = await worker.fetch(req("POST", "/v1/feedback", {
  kind: "bug", title: "标题", body: "正文内容足够长",
}), env);
assert.equal(res.status, 429);
data = await res.json();
assert.equal(data.error, "upstream_rate_limited");
assert.notEqual(JSON.stringify(data).includes("secret"), true);

// 通用模板：产品名、来源文案和反馈类型可由部署环境配置
const customCalls = [];
globalThis.fetch = async (url, init) => {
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

globalThis.fetch = originalFetch;
console.log("feedback relay tests passed");
