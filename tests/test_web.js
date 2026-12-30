#!/usr/bin/env node
// 网页版安全回归：转义、链接白名单、API 错误 JSON 不当成功
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
const scripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map(m => m[1]);
assert.ok(scripts.length > 0, 'index.html 里没有内联脚本');

const sandbox = {
  console,
  URL,
  setTimeout,
  clearTimeout,
  AbortController,
  fetch: async () => { throw new Error('fetch 未设置 mock'); },
};
sandbox.globalThis = sandbox;
vm.createContext(sandbox);
for (const code of scripts) vm.runInContext(code, sandbox, { filename: 'index.html' });

const api = sandbox.__mirrorhub;
assert.ok(api, '没有暴露 __mirrorhub 测试入口');

// HTML 转义
assert.strictEqual(api.esc('<img onerror="x">&\''), '&lt;img onerror=&quot;x&quot;&gt;&amp;&#39;');
assert.strictEqual(api.esc(null), '');

// 只放行 GitHub HTTPS 链接
assert.strictEqual(api.safeHref('https://github.com/a/b/releases'), 'https://github.com/a/b/releases');
assert.strictEqual(api.safeHref('https://raw.githubusercontent.com/a/b/c'), 'https://raw.githubusercontent.com/a/b/c');
assert.strictEqual(api.safeHref('http://github.com/a/b'), '');
assert.strictEqual(api.safeHref('javascript:alert(1)'), '');
assert.strictEqual(api.safeHref('https://github.com.evil.example/a'), '');
assert.strictEqual(api.safeHref('https://evil.example/github.com'), '');

// API 错误 JSON
assert.strictEqual(api.apiError({ message: 'rate limit' }), true);
assert.strictEqual(api.apiError({ documentation_url: 'https://docs.github.com' }), true);
assert.strictEqual(api.apiError([]), false);
assert.strictEqual(api.apiError(null), false);

// 用户输入与节点 URL 必须转义
const out = api.outputHtml(
  { cap: 'raw', owner: '<img src=x onerror=1>', repo: 'repo', ref: '"><script>1</script>', path: '<b>p</b>', file: 'f', fromBlob: true },
  [{ url: 'https://mirror.example/" onmouseover="alert(1)', latency: 12 }],
);
assert.ok(!out.parsed.includes('<img src=x'), 'parsed 未转义 owner');
assert.ok(!out.parsed.includes('<script>'), 'parsed 未转义 ref');
assert.ok(!out.output.includes('" onmouseover="alert(1)'), 'output 属性未转义');
assert.ok(out.output.includes('&quot; onmouseover=&quot;alert(1)'), 'output 属性应转义');
assert.ok(out.output.includes('12ms'));

// Release 字段转义，原始链接仅允许 GitHub HTTPS
api.__setData({ nodes: [] });
const rel = api.releasesHtml('owner', 'repo', [{
  tag_name: '<img onerror=1>',
  published_at: '2026-01-02T00:00:00Z',
  prerelease: false,
  assets: [
    { name: '<script>alert(1)</script>', size: 2048, browser_download_url: 'javascript:alert(1)' },
    { name: 'ok.apk', size: 4096, browser_download_url: 'https://github.com/owner/repo/releases/download/v1/ok.apk' },
  ],
}]);
assert.ok(!rel.includes('<img onerror=1>'), 'Release tag 未转义');
assert.ok(!rel.includes('<script>'), '附件名未转义');
assert.ok(!rel.includes('javascript:alert'), '危险链接不应进入 href');
assert.ok(rel.includes('href="https://github.com/owner/repo/releases/download/v1/ok.apk"'), 'GitHub 链接应保留');

// 最新 Release 解析：跳过 draft/无 APK 的版本，摘要格式校验
assert.strictEqual(api.normalizeDigest('sha256:' + 'A'.repeat(64)), 'a'.repeat(64));
assert.strictEqual(api.normalizeDigest('sha256:bad'), '');
assert.strictEqual(api.normalizeDigest(null), '');
const latest = api.parseLatestRelease([
  { tag_name: 'v3', draft: true, assets: [{ name: 'a.apk', size: 1, browser_download_url: 'https://github.com/o/r/releases/download/v3/a.apk' }] },
  { tag_name: 'v2', draft: false, prerelease: false, published_at: '2026-01-02T00:00:00Z', assets: [{ name: 'notes.txt', size: 1, browser_download_url: 'https://github.com/o/r/releases/download/v2/notes.txt' }] },
  { tag_name: 'v1', draft: false, prerelease: true, published_at: '2026-01-01T00:00:00Z', html_url: 'https://github.com/o/r/releases/tag/v1', assets: [
    { name: 'app.apk', size: 2048, browser_download_url: 'https://github.com/o/r/releases/download/v1/app.apk', digest: 'sha256:' + 'B'.repeat(64) },
  ] },
], 'o', 'r');
assert.ok(latest, '应找到带 APK 的 Release');
assert.strictEqual(latest.tag, 'v1');
assert.strictEqual(latest.prerelease, true);
assert.strictEqual(latest.asset.name, 'app.apk');
assert.strictEqual(latest.asset.officialUrl, 'https://github.com/o/r/releases/download/v1/app.apk');
assert.strictEqual(latest.asset.digest, 'b'.repeat(64));
assert.strictEqual(api.parseLatestRelease([], 'o', 'r'), null);
const view = api.releaseViewModel(latest);
assert.strictEqual(view.title, 'MirrorHub v1');
assert.strictEqual(view.badge, '测试预览版');
assert.ok(view.meta.includes('app.apk'));
assert.ok(view.meta.includes('2 KB'));

// fetchApi：节点返回 GitHub 错误 JSON 时跳过，继续下一个/直连
const calls = [];
sandbox.fetch = async (url) => {
  calls.push(String(url));
  if (String(url).startsWith('https://node1.test/')) {
    return { ok: true, status: 200, json: async () => ({ message: 'API rate limit exceeded' }) };
  }
  if (String(url).startsWith('https://node2.test/')) {
    return { ok: false, status: 502, json: async () => ({}) };
  }
  if (String(url) === 'https://api.github.com/repos/a/b/releases') {
    return { ok: true, status: 200, json: async () => [{ tag_name: 'v1' }] };
  }
  throw new Error('unexpected ' + url);
};
api.__setData({
  nodes: [
    { url: 'https://node1.test', domain: 'node1.test', capabilities: ['api'], latency_ms: 1 },
    { url: 'https://node2.test', domain: 'node2.test', capabilities: ['api'], latency_ms: 2 },
  ],
});
(async () => {
  const res = await api.fetchApi('repos/a/b/releases');
  assert.deepStrictEqual(res.json, [{ tag_name: 'v1' }]);
  assert.strictEqual(res.node, null);
  assert.deepStrictEqual(calls, [
    'https://node1.test/https://api.github.com/repos/a/b/releases',
    'https://node2.test/https://api.github.com/repos/a/b/releases',
    'https://api.github.com/repos/a/b/releases',
  ]);

  // 全部 404 才判 notfound
  sandbox.fetch = async () => ({ ok: false, status: 404 });
  await assert.rejects(() => api.fetchApi('repos/a/missing/releases'), /notfound/);
  console.log('web tests passed');
})().catch((err) => {
  console.error(err);
  process.exit(1);
});