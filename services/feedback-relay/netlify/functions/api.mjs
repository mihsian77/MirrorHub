// MirrorHub 中性只读入口：把配置、节点快照和应用更新元数据代理到不含个人账号的域名下。
// 响应里不返回 GitHub 仓库地址；更新包的下载入口在服务端解析最新 Release 后重定向。

const FILES = {
  "/v1/config/feedback.json": { path: "feedback.json", type: "application/json; charset=utf-8" },
  "/v1/config/feedback.sig": { path: "feedback.sig", type: "text/plain; charset=utf-8" },
  "/v1/data/mirrors.json": { path: "mirrors.json", type: "application/json; charset=utf-8" },
  "/v1/data/mirrors.sig": { path: "mirrors.sig", type: "text/plain; charset=utf-8" },
  "/v1/data/bootstrap.json": { path: "bootstrap.json", type: "application/json; charset=utf-8" },
};

const RELEASE_CACHE_MS = 5 * 60 * 1000;
let releaseCache = { at: 0, data: null };

export const config = {
  path: [
    "/v1/config/feedback.json",
    "/v1/config/feedback.sig",
    "/v1/data/mirrors.json",
    "/v1/data/mirrors.sig",
    "/v1/data/bootstrap.json",
    "/v1/app-release",
    "/v1/app-download/*",
  ],
};

export default async function handler(request) {
  if (request.method !== "GET") return json({ ok: false, error: "method_not_allowed" }, 405, { Allow: "GET" });
  const url = new URL(request.url);
  if (FILES[url.pathname]) return proxyFile(url.pathname);
  if (url.pathname === "/v1/app-release") return appRelease(url.origin);
  if (url.pathname.startsWith("/v1/app-download/")) return appDownload(url);
  return json({ ok: false, error: "not_found" }, 404);
}

async function proxyFile(pathname) {
  const file = FILES[pathname];
  const repo = (process.env.GITHUB_REPO || "mihsian77/MirrorHub").trim();
  const branch = (process.env.GITHUB_BRANCH || "main").trim();
  if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo) || !/^[A-Za-z0-9_.-]+$/.test(branch)) {
    return json({ ok: false, error: "service_not_configured" }, 503);
  }
  let upstream;
  try {
    upstream = await fetch(`https://raw.githubusercontent.com/${repo}/${branch}/${file.path}`, {
      headers: { "User-Agent": "MirrorHub-Data-Proxy" },
    });
  } catch {
    return json({ ok: false, error: "upstream_unreachable" }, 503);
  }
  if (!upstream.ok) return json({ ok: false, error: "upstream_error" }, 502);
  return new Response(await upstream.text(), {
    status: 200,
    headers: {
      "Content-Type": file.type,
      "Cache-Control": "public, max-age=300",
    },
  });
}

async function loadLatestRelease() {
  if (releaseCache.data && Date.now() - releaseCache.at < RELEASE_CACHE_MS) return releaseCache.data;
  const repo = (process.env.GITHUB_REPO || "mihsian77/MirrorHub").trim();
  const owner = repo.includes("/") ? repo.split("/")[0] : "";
  const upstream = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, {
    headers: {
      Accept: "application/vnd.github+json",
      "User-Agent": "MirrorHub-Data-Proxy",
      "X-GitHub-Api-Version": "2022-11-28",
    },
  });
  if (!upstream.ok) throw new Error(`upstream_${upstream.status}`);
  const release = await upstream.json();
  if (!release || release.draft || release.prerelease || typeof release.tag_name !== "string") {
    throw new Error("invalid_release");
  }
  const data = {
    tag_name: release.tag_name,
    name: sanitizeReleaseText(typeof release.name === "string" ? release.name : null, owner),
    body: sanitizeReleaseText(typeof release.body === "string" ? release.body : null, owner),
    published_at: typeof release.published_at === "string" ? release.published_at : null,
    draft: false,
    prerelease: false,
    assets: (Array.isArray(release.assets) ? release.assets : []).map((asset) => ({
      name: asset.name,
      size: asset.size,
      digest: asset.digest || null,
      browser_download_url: asset.browser_download_url,
    })),
  };
  releaseCache = { at: Date.now(), data };
  return data;
}

function sanitizeReleaseText(value, owner) {
  if (typeof value !== "string") return null;
  const safeOwner = (owner || "").trim();
  if (!safeOwner) return value;
  const escaped = safeOwner.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const pattern = new RegExp(
    `(?:https?:\\/\\/)?(?:www\\.)?(?:github\\.com|raw\\.githubusercontent\\.com)\\/${escaped}(?:\\/[^\\s)\\]<>"'，。；、]*)?`,
    "gi",
  );
  return value.replace(pattern, "[已隐藏]");
}

async function appRelease(origin) {
  let release;
  try {
    release = await loadLatestRelease();
  } catch {
    return json({ ok: false, error: "upstream_unavailable" }, 503);
  }
  const payload = {
    ...release,
    html_url: null,
    assets: release.assets.map((asset) => ({
      name: asset.name,
      size: asset.size,
      digest: asset.digest,
      browser_download_url: `${origin}/v1/app-download/${encodeURIComponent(asset.name)}`,
    })),
  };
  return json(payload, 200, { "Cache-Control": "public, max-age=300" });
}

async function appDownload(url) {
  const raw = url.pathname.slice("/v1/app-download/".length);
  let name;
  try {
    name = decodeURIComponent(raw);
  } catch {
    return json({ ok: false, error: "invalid_asset" }, 400);
  }
  if (!/^[A-Za-z0-9._-]+$/.test(name) || !name.toLowerCase().endsWith(".apk")) {
    return json({ ok: false, error: "invalid_asset" }, 400);
  }
  let release;
  try {
    release = await loadLatestRelease();
  } catch {
    return json({ ok: false, error: "upstream_unavailable" }, 503);
  }
  const asset = release.assets.find((item) => item.name === name);
  if (!asset || typeof asset.browser_download_url !== "string" || !asset.browser_download_url.startsWith("https://github.com/")) {
    return json({ ok: false, error: "asset_not_found" }, 404);
  }
  return new Response(null, {
    status: 302,
    headers: { Location: asset.browser_download_url, "Cache-Control": "no-store" },
  });
}

function json(value, status = 200, headers = {}) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...headers },
  });
}