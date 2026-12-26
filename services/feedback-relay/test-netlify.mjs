import assert from "node:assert/strict";
import handler, { config as feedbackConfig } from "./netlify/functions/feedback.mjs";
import healthHandler, { config as healthConfig } from "./netlify/functions/feedback-health.mjs";

assert.deepEqual(feedbackConfig.rateLimit, { windowLimit: 5, windowSize: 60, aggregateBy: ["ip", "domain"] });
assert.equal(healthConfig.path, "/v1/health/feedback");

process.env.GITHUB_TOKEN = "test-token";
process.env.GITHUB_REPO = "mihsian77/MirrorHub";
process.env.FEEDBACK_EXPECTED_PROJECTS = "mirrorhub";

let calls = 0;
let lastSent = null;
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  calls++;
  lastSent = JSON.parse(init.body);
  assert.equal(url, "https://api.github.com/repos/mihsian77/MirrorHub/issues");
  assert.equal(init.headers.Authorization, "Bearer test-token");
  return new Response(JSON.stringify({ html_url: "https://github.com/mihsian77/MirrorHub/issues/43" }), { status: 201 });
};

const endpoint = "https://mirrorhub-feedback.netlify.app/v1/feedback";
const ip = { "x-nf-client-connection-ip": "203.0.113.9" };

let res = await handler(new Request(endpoint, {
  method: "POST",
  headers: { "Content-Type": "application/json", ...ip },
  body: JSON.stringify({
    kind: "bug", title: "[反馈] 直连测试", body: "无 VPN 直连中继提交",
    app_version: "0.4.0", app_version_code: 6, android_api: 34, abis: "arm64-v8a",
  }),
}));
assert.equal(res.status, 200);
const data = await res.json();
assert.equal(data.ok, true);
assert.equal("issue_url" in data, false);
assert.equal(calls, 1);
assert.equal(lastSent.body.includes("### 类型"), false);
assert.equal(lastSent.body.split("### 描述").length, 2);

res = await handler(new Request(endpoint, { method: "GET", headers: ip }));
assert.equal(res.status, 405);

res = await handler(new Request(endpoint, {
  method: "POST",
  headers: { "Content-Type": "application/json", "x-nf-client-connection-ip": "203.0.113.10" },
  body: JSON.stringify({ kind: "bug", title: "标题", body: "正文内容足够长" }),
}));
assert.equal(res.status, 200);

res = await handler(new Request(endpoint, {
  method: "POST",
  headers: { "Content-Type": "application/json", "x-nf-client-connection-ip": "203.0.113.99" },
  body: JSON.stringify({ kind: "bug", title: "标题", body: "正文内容足够长", website: "spam" }),
}));
assert.equal(res.status, 400);

// 同一 IP 超过 5 次/分钟后返回 429，且不调用 GitHub
calls = 0;
let limited = null;
for (let i = 0; i < 6; i++) {
  res = await handler(new Request(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-nf-client-connection-ip": "203.0.113.77" },
    body: JSON.stringify({ kind: "bug", title: "限流测试", body: "正文内容足够长" }),
  }));
  if (i === 5) limited = { status: res.status, data: await res.json() };
}
assert.equal(limited.status, 429);
assert.equal(limited.data.error, "rate_limited");
assert.equal(calls, 5);

// 同一 Netlify 连接 IP 伪造不同 CF-Connecting-IP 仍合并到同一限流桶
calls = 0;
const spoofedStatuses = [];
for (let i = 0; i < 6; i++) {
  res = await handler(new Request(endpoint, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-nf-client-connection-ip": "203.0.113.88",
      "CF-Connecting-IP": `198.51.100.${i}`,
    },
    body: JSON.stringify({ kind: "bug", title: "伪造头限流测试", body: "正文内容足够长" }),
  }));
  spoofedStatuses.push(res.status);
}
assert.deepEqual(spoofedStatuses.slice(0, 5), [200, 200, 200, 200, 200]);
assert.equal(spoofedStatuses[5], 429);
assert.equal(calls, 5);

// 共享项目路由：适配层把 FEEDBACK_PROJECTS 声明的 token 环境变量传给 worker
process.env.FEEDBACK_PROJECTS = JSON.stringify({
  emubox: {
    repo: "mihsian77/Emubox",
    token_env: "GITHUB_TOKEN_EMUBOX",
    app_name: "EmuBox",
    kinds: { bug: "[反馈]", suggestion: "[建议]" },
  },
});
process.env.GITHUB_TOKEN_EMUBOX = "token-emubox";
const sharedSeen = [];
globalThis.fetch = async (url, init) => {
  if (init && init.method === "GET") return new Response("[]", { status: 200 });
  sharedSeen.push({ url, init });
  return new Response("{}", { status: 201 });
};
res = await handler(new Request(endpoint, {
  method: "POST",
  headers: { "Content-Type": "application/json", "x-nf-client-connection-ip": "203.0.113.120" },
  body: JSON.stringify({
    project: "emubox", kind: "suggestion", title: "共享站点测试", body: "无需单独部署站点",
    app_version: "1.0.0", app_version_code: 1, android_api: 34,
  }),
}));
assert.equal(res.status, 200);
assert.equal(sharedSeen.length, 1);
assert.equal(sharedSeen[0].url, "https://api.github.com/repos/mihsian77/Emubox/issues");
assert.equal(sharedSeen[0].init.headers.Authorization, "Bearer token-emubox");
res = await handler(new Request(endpoint, {
  method: "POST",
  headers: { "Content-Type": "application/json", "x-nf-client-connection-ip": "203.0.113.121" },
  body: JSON.stringify({ project: "unknown", kind: "bug", title: "标题", body: "正文内容足够长" }),
}));
assert.equal(res.status, 400);
assert.equal((await res.json()).error, "invalid_project");
assert.equal(sharedSeen.length, 1);

// 写路径健康检查：独立密钥、空标题 422 探针，不创建 Issue
process.env.HEALTH_CHECK_TOKEN = "health-secret";
const healthUrl = "https://mirrorhub-feedback.netlify.app/v1/health/feedback";
process.env.GITHUB_TOKEN_EMUBOX = "token-emubox";
process.env.FEEDBACK_EXPECTED_PROJECTS = "mirrorhub,emubox";
let healthCalls = [];
globalThis.fetch = async (url, init) => {
  healthCalls.push({ url, init });
  return new Response("{}", { status: 422 });
};
res = await healthHandler(new Request(healthUrl, { method: "GET" }));
assert.equal(res.status, 401);
assert.equal(healthCalls.length, 0);

res = await healthHandler(new Request(healthUrl, {
  method: "GET",
  headers: { Authorization: "Bearer wrong-secret" },
}));
assert.equal(res.status, 401);
assert.equal(healthCalls.length, 0);

res = await healthHandler(new Request(healthUrl, {
  method: "GET",
  headers: { Authorization: "Bearer health-secret" },
}));
assert.equal(res.status, 200);
let healthData = await res.json();
assert.equal(healthData.ok, true);
assert.deepEqual(healthData.projects.map((item) => item.project).sort(), ["emubox", "mirrorhub"]);
assert.equal(healthCalls.length, 2);
assert.equal(healthCalls[0].init.method, "POST");
assert.equal(healthCalls[0].init.body, "{}");
assert.equal(healthCalls[0].url, "https://api.github.com/repos/mihsian77/Emubox/issues");
assert.equal(healthCalls[0].init.headers.Authorization, "Bearer token-emubox");
assert.equal(healthCalls[1].url, "https://api.github.com/repos/mihsian77/MirrorHub/issues");
assert.equal(healthCalls[1].init.headers.Authorization, "Bearer test-token");

// 期望项目列表缺少项目时健康检查失败，但不影响其余项目探针
process.env.FEEDBACK_EXPECTED_PROJECTS = "mirrorhub,emubox,hoshigal";
healthCalls = [];
res = await healthHandler(new Request(healthUrl, {
  method: "GET",
  headers: { Authorization: "Bearer health-secret" },
}));
assert.equal(res.status, 503);
healthData = await res.json();
assert.equal(healthData.ok, false);
assert.equal(healthData.projects.find((item) => item.project === "hoshigal").error, "project_missing");
assert.equal(healthCalls.length, 2);
process.env.FEEDBACK_EXPECTED_PROJECTS = "mirrorhub,emubox";

delete process.env.GITHUB_TOKEN_EMUBOX;
healthCalls = [];
res = await healthHandler(new Request(healthUrl, {
  method: "GET",
  headers: { Authorization: "Bearer health-secret" },
}));
assert.equal(res.status, 503);
healthData = await res.json();
assert.equal(healthData.ok, false);
assert.equal(healthData.projects.find((item) => item.project === "emubox").error, "token_missing");
assert.equal(healthData.projects.find((item) => item.project === "mirrorhub").ok, true);
assert.equal(healthCalls.length, 1);

process.env.GITHUB_TOKEN_EMUBOX = "token-emubox";
globalThis.fetch = async () => new Response("{}", { status: 403 });
res = await healthHandler(new Request(healthUrl, {
  method: "GET",
  headers: { Authorization: "Bearer health-secret" },
}));
assert.equal(res.status, 503);
healthData = await res.json();
assert.equal(healthData.projects[0].error, "upstream_forbidden_or_rate_limited");

delete process.env.HEALTH_CHECK_TOKEN;
res = await healthHandler(new Request(healthUrl, {
  method: "GET",
  headers: { Authorization: "Bearer health-secret" },
}));
assert.equal(res.status, 503);
assert.equal((await res.json()).error, "health_not_configured");

delete process.env.FEEDBACK_PROJECTS;
delete process.env.FEEDBACK_EXPECTED_PROJECTS;
delete process.env.GITHUB_TOKEN_EMUBOX;
globalThis.fetch = originalFetch;
console.log("feedback relay netlify tests passed");