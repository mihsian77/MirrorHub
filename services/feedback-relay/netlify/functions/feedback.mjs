// 匿名反馈中继：Netlify Functions 入口，复用 worker.js 的校验、项目路由和 GitHub 提交逻辑。
// MirrorHub 使用 GITHUB_TOKEN；其他项目在 FEEDBACK_PROJECTS 中配置各自的 token 环境变量，均只保留 Issues 写权限。
// 不记录请求来源。

import worker from "../../worker.js";

export const config = {
  path: "/v1/feedback",
  // Netlify 平台侧限流（所有套餐支持代码规则）：每个 IP 每 60 秒最多 5 次，按域名+IP 聚合。
  // 平台计数有最多约 10 秒延迟；函数内内存限流继续保留作第二层。
  rateLimit: {
    windowLimit: 5,
    windowSize: 60,
    aggregateBy: ["ip", "domain"],
  },
};

const localLimiter = createRateLimiter(5, 60_000);

export default async function handler(request) {
  const headers = new Headers(request.headers);
  if (!headers.has("CF-Connecting-IP")) {
    const forwarded = (headers.get("x-forwarded-for") || "").split(",")[0].trim();
    const clientIp = headers.get("x-nf-client-connection-ip") || forwarded || "unknown";
    headers.set("CF-Connecting-IP", clientIp);
  }
  return worker.fetch(new Request(request, { headers }), buildWorkerEnv({ FEEDBACK_RATE_LIMITER: localLimiter }));
}

/** 只把 worker 需要的配置和 FEEDBACK_PROJECTS 声明的 token 环境变量带入，不暴露其他平台环境变量。 */
export function buildWorkerEnv(extra = {}) {
  const env = {
    GITHUB_TOKEN: process.env.GITHUB_TOKEN || "",
    GITHUB_REPO: process.env.GITHUB_REPO || "mihsian77/MirrorHub",
    ISSUE_LABELS: process.env.ISSUE_LABELS || "",
    APP_NAME: process.env.APP_NAME || "",
    SOURCE_LABEL: process.env.SOURCE_LABEL || "",
    FEEDBACK_KINDS: process.env.FEEDBACK_KINDS || "",
    FEEDBACK_PROJECTS: process.env.FEEDBACK_PROJECTS || "",
    FEEDBACK_EXPECTED_PROJECTS: process.env.FEEDBACK_EXPECTED_PROJECTS || "",
    ...extra,
  };
  for (const name of projectTokenEnvNames(env.FEEDBACK_PROJECTS)) {
    env[name] = process.env[name] || "";
  }
  return env;
}

/** 只复制 FEEDBACK_PROJECTS 声明的 token 环境变量，不把平台上的其他环境变量带进 worker。 */
export function projectTokenEnvNames(raw) {
  if (typeof raw !== "string" || !raw.trim()) return [];
  let parsed;
  try {
    parsed = JSON.parse(raw);
  } catch {
    return [];
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return [];
  const names = new Set();
  for (const cfg of Object.values(parsed)) {
    if (!cfg || typeof cfg !== "object" || Array.isArray(cfg)) continue;
    const name = typeof cfg.token_env === "string" ? cfg.token_env.trim() : "";
    if (/^[A-Z][A-Z0-9_]{0,63}$/.test(name)) names.add(name);
  }
  return [...names];
}

/** 单实例内存限流；Netlify 多实例下是尽力而为，不能替代平台侧限流或 GitHub 凭据最小权限。 */
export function createRateLimiter(limit = 5, windowMs = 60_000) {
  const buckets = new Map();
  return {
    async limit({ key }) {
      const now = Date.now();
      const start = now - (now % windowMs);
      if (buckets.size > 2000) {
        for (const [bucketKey, bucket] of buckets) {
          if (bucket.start !== start) buckets.delete(bucketKey);
        }
      }
      const current = buckets.get(key);
      if (!current || current.start !== start) {
        buckets.set(key, { start, count: 1 });
        return { success: true };
      }
      current.count += 1;
      return { success: current.count <= limit };
    },
  };
}