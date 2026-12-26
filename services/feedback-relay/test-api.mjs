import assert from "node:assert/strict";
import handler from "./netlify/functions/api.mjs";

process.env.GITHUB_REPO = "example/repo";

let calls = [];
const originalFetch = globalThis.fetch;
globalThis.fetch = async (url) => {
  calls.push(url);
  if (String(url).startsWith("https://raw.githubusercontent.com/example/repo/main/")) {
    if (String(url).endsWith("feedback.sig")) return new Response("sig-body", { status: 200 });
    if (String(url).endsWith("feedback.json")) {
      return new Response('{"relay_urls":["https://relay.example"]}', { status: 200 });
    }
    return new Response('{"updated_at":"2026-12-25T00:00:00Z","nodes":[]}', { status: 200 });
  }
  if (String(url) === "https://api.github.com/repos/example/repo/releases/latest") {
    return new Response(JSON.stringify({
      tag_name: "v0.4.1",
      name: "MirrorHub 0.4.1 https://github.com/example/repo",
      body: "notes https://github.com/example/repo/releases/tag/v0.4.1，以及 github.com/example/repo。",
      html_url: "https://github.com/example/repo/releases/tag/v0.4.1",
      published_at: "2026-12-25T00:00:00Z",
      draft: false,
      prerelease: false,
      assets: [
        {
          name: "mirrorhub-0.4.1.apk",
          size: 123,
          digest: "sha256:abc",
          browser_download_url: "https://github.com/example/repo/releases/download/v0.4.1/mirrorhub-0.4.1.apk",
        },
      ],
    }), { status: 200 });
  }
  throw new Error("unexpected fetch " + url);
};

const origin = "https://mirrorhub-feedback.netlify.app";

let res = await handler(new Request(`${origin}/v1/config/feedback.json`));
assert.equal(res.status, 200);
assert.equal(await res.text(), '{"relay_urls":["https://relay.example"]}');
assert.equal(calls.at(-1), "https://raw.githubusercontent.com/example/repo/main/feedback.json");

res = await handler(new Request(`${origin}/v1/config/feedback.sig`));
assert.equal(res.status, 200);
assert.equal(await res.text(), "sig-body");

res = await handler(new Request(`${origin}/v1/data/mirrors.json`));
assert.equal(res.status, 200);
assert.match(await res.text(), /updated_at/);

res = await handler(new Request(`${origin}/v1/app-release`));
assert.equal(res.status, 200);
const release = await res.json();
assert.equal(release.tag_name, "v0.4.1");
assert.equal(release.html_url, null);
assert.equal(release.assets[0].browser_download_url, `${origin}/v1/app-download/mirrorhub-0.4.1.apk`);
assert.equal(JSON.stringify(release).includes("github.com"), false);
assert.equal(JSON.stringify(release).includes("example/repo"), false);
assert.equal(release.name, "MirrorHub 0.4.1 [已隐藏]");
assert.equal(release.body, "notes [已隐藏]，以及 [已隐藏]。");

const releaseCalls = calls.length;
res = await handler(new Request(`${origin}/v1/app-download/mirrorhub-0.4.1.apk`));
assert.equal(res.status, 302);
assert.equal(res.headers.get("location"), "https://github.com/example/repo/releases/download/v0.4.1/mirrorhub-0.4.1.apk");
assert.equal(calls.length, releaseCalls, "release metadata should be cached");

res = await handler(new Request(`${origin}/v1/app-download/other.apk`));
assert.equal(res.status, 404);
res = await handler(new Request(`${origin}/v1/app-download/..%2Fsecret`));
assert.equal(res.status, 400);
res = await handler(new Request(`${origin}/v1/app-release`, { method: "POST" }));
assert.equal(res.status, 405);

globalThis.fetch = originalFetch;
console.log("neutral data api tests passed");
