# 匿名反馈中继

客户端「设置 → 反馈与提交」在配置了中继地址时走匿名中继提交，中继把请求写成仓库 Issue。当前仓库根目录 `feedback.json` 的 `relay_urls` 为空，尚未部署中继；此时应用会提示通道未配置，保留表单内容并改用复制、系统分享或 GitHub 网页提交。

客户端同时读取 `feedback.json` 与 `feedback.sig`，用内置 Ed25519 数据公钥验签；缺签名、验签失败或被篡改时忽略远端配置，回退安装包内置配置。部署后把地址填入 `feedback.json` 并推送，健康检查工作流会用 `DATA_SIGNING_KEY` 自动生成或更新 `feedback.sig`，客户端验签通过后生效，不需要重新发版。

## 为什么需要中继

GitHub 新建 Issue 必须带认证。把带 `issues: write` 权限的 token 放进 APK，任何人拆包都能拿到并滥用；纯静态仓库也没有可写入口。中继只在服务端保存 token，客户端只拿到中继地址。

## 部署 Worker

需要：Cloudflare 账号、Node.js 18+（本地校验用）。

1. 在 GitHub 创建 fine-grained personal access token：
   - Repository access 只选 `mihsian77/MirrorHub`
   - Permissions 只给 `Issues: Read and write`
2. 安装 Wrangler 并登录：

   ```bash
   npm install -g wrangler
   wrangler login
   ```

3. 进入 `services/feedback-relay/`，写入密钥并部署：

   ```bash
   wrangler secret put GITHUB_TOKEN
   wrangler deploy
   ```

   `wrangler.toml` 里已经填好 `GITHUB_REPO = "mihsian77/MirrorHub"`。如果 GitHub 账号名下没有对应名字的 Worker 子域，部署后 Wrangler 会输出实际地址。

4. 可选：创建 KV namespace 并绑定为 `FEEDBACK_KV`，用于按客户端 `request_id` 去重 24 小时，避免超时换中继重试重复建 Issue：

   ```bash
   wrangler kv namespace create FEEDBACK_KV
   ```

   把输出的 namespace id 写进 `wrangler.toml`：

   ```toml
   [[kv_namespaces]]
   binding = "FEEDBACK_KV"
   id = "<namespace id>"
   ```

5. 可选：在 `wrangler.toml` 绑定 Workers Rate Limiting（未绑定则跳过该检查）：

   ```toml
   [[ratelimits]]
   name = "FEEDBACK_RATE_LIMITER"
   namespace_id = "1001"
   simple = { limit = 5, period = 60 }
   ```

   绑定后 Worker 会用 `CF-Connecting-IP` 的 SHA-256 作为 key 限流，超限返回 `429 rate_limited`，不调用 GitHub。同时仍建议在 Worker 的控制台或 Cloudflare Dashboard 给路由加一条速率限制规则（例如每 IP 每分钟 5 次），避免被刷 Issue。
6. 把部署后的 https 地址填进仓库根目录 `feedback.json`：

   ```json
   {
     "relay_urls": ["https://你的-worker地址.workers.dev"]
   }
   ```

   有国内可直连的反向代理或自建服务时，按返回顺序填多个地址即可，客户端会依次重试。地址只允许 https，最多 5 个。
7. 提交并推送根目录 `feedback.json`；健康检查工作流会自动把它和签名同步到 `client/app/src/main/assets/` 并提交 `feedback.sig`。本地改完配置先执行 `python3 scripts/sync_client_assets.py`，再跑 `python3 scripts/validate.py` 校验配置格式、assets 副本与已有签名。客户端下次打开反馈页会通过镜像候选成对拉取配置与签名，验签通过后不用重新发版。

## 接口契约

`POST /v1/feedback`

请求体：

```json
{
  "kind": "bug",
  "title": "[反馈] 标题",
  "body": "Markdown 正文",
  "node_url": "",
  "contact": "",
  "app_version": "0.4.0",
  "app_version_code": 6,
  "android_api": 34,
  "abis": "arm64-v8a",
  "request_id": "550e8400-e29b-41d4-a716-446655440000",
  "website": ""
}
```

响应：

- 成功 `200`：`{"ok":true,"issue_url":"https://github.com/mihsian77/MirrorHub/issues/123"}`
- 校验失败 `400`：`{"ok":false,"error":"..."}`
- 限流 `429`：`{"ok":false,"error":"rate_limited"}`（Worker Rate Limiting 绑定）或 `{"ok":false,"error":"upstream_rate_limited"}`（GitHub 上游限流）
- 未配置 token `503`：`{"ok":false,"error":"relay_not_configured"}`

服务端只接受 `POST`，请求体上限 64 KB；`website` 是蜜罐字段，非空直接拒绝；`request_id` 可选，只接受字母数字和 `._-`，配置 KV 后按它去重。`kind` 只允许 `bug` / `node`；`node` 类型必须带合法 https `node_url`。服务端不会把 GitHub API 的原始错误返回给客户端。反馈配置 `feedback.json` 由健康检查工作流同步生成 Ed25519 分离签名 `feedback.sig`，客户端缺签名或验签失败时不会采用。

## 本地校验

```bash
node services/feedback-relay/test.mjs
```

测试不访问真实 GitHub，覆盖方法、内容类型、蜜罐、字段校验、响应格式、可选 KV 去重与可选 Rate Limiting 绑定。
