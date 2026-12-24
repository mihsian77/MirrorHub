import assert from "node:assert/strict";
import handler from "./netlify/functions/feedback.mjs";

process.env.GITHUB_TOKEN = "test-token";
process.env.GITHUB_REPO = "mihsian77/MirrorHub";

let calls = 0;
let lastSent = null;
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url, init) => {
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
assert.equal(data.issue_url, "https://github.com/mihsian77/MirrorHub/issues/43");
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

globalThis.fetch = originalFetch;
console.log("feedback relay netlify tests passed");