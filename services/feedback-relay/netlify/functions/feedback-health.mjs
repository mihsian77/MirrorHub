// 反馈中继写路径健康检查：需要独立密钥；用空标题探针验证各项目 token 可写 Issues，不创建 Issue。

import { createHash, timingSafeEqual } from "node:crypto";
import { checkFeedbackHealth } from "../../worker.js";
import { buildWorkerEnv } from "./feedback.mjs";

export const config = {
  path: "/v1/health/feedback",
  rateLimit: {
    windowLimit: 30,
    windowSize: 60,
    aggregateBy: ["ip", "domain"],
  },
};

export default async function handler(request) {
  if (request.method !== "GET") return json({ ok: false, error: "method_not_allowed" }, 405, { Allow: "GET" });
  const expected = (process.env.HEALTH_CHECK_TOKEN || "").trim();
  if (!expected) return json({ ok: false, error: "health_not_configured" }, 503);
  if (!authorized(request.headers.get("authorization"), expected)) {
    return json({ ok: false, error: "unauthorized" }, 401);
  }
  const result = await checkFeedbackHealth(buildWorkerEnv());
  return json(result.body, result.status);
}

function authorized(header, expected) {
  const match = /^Bearer\s+(.+)$/i.exec(header || "");
  if (!match) return false;
  const provided = createHash("sha256").update(match[1]).digest();
  const target = createHash("sha256").update(expected).digest();
  return timingSafeEqual(provided, target);
}

function json(value, status = 200, headers = {}) {
  return new Response(JSON.stringify(value), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...headers,
    },
  });
}