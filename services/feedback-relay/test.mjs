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
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url, init) => {
  calls++;
  const sent = JSON.parse(init.body);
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
assert.equal(data.issue_url, "https://github.com/mihsian77/MirrorHub/issues/42");
assert.equal(calls, 1);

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

globalThis.fetch = originalFetch;
console.log("feedback relay tests passed");
