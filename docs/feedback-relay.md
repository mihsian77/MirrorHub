# 匿名反馈中继

客户端「设置 → 反馈与提交」在配置了中继地址时走匿名中继提交，中继把请求写成仓库 Issue。`relay_urls` 为空时，应用会提示通道未配置，保留表单内容并改用复制或系统分享。

客户端同时读取 `feedback.json` 与 `feedback.sig`，用内置 Ed25519 数据公钥验签；缺签名、验签失败或被篡改时忽略远端配置，回退安装包内置配置。部署后把地址填入 `feedback.json` 并推送，健康检查工作流会用 `DATA_SIGNING_KEY` 自动生成或更新 `feedback.sig`，客户端验签通过后生效，不需要重新发版。

## 为什么需要中继

GitHub 新建 Issue 必须带认证。把带 `issues: write` 权限的 token 放进 APK，任何人拆包都能拿到并滥用；纯静态仓库也没有可写入口。中继只在服务端保存 token，客户端只拿到中继地址。

## 复用到其他项目

中继代码不绑定 MirrorHub 的文案和仓库，复制到其他项目时只需要改部署环境变量，不需要改 `worker.js`：

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `GITHUB_REPO` | `mihsian77/MirrorHub` | 接收 Issue 的仓库，必须是 `owner/repo`；其他项目必须改成自己的仓库 |
| `GITHUB_TOKEN` | 无 | 仅对目标仓库有 `Issues: Read and write` 权限的 fine-grained token，不能复用其他项目的 token |
| `ISSUE_LABELS` | 空 | 可选，最多 3 个逗号分隔的标签 |
| `APP_NAME` | `MirrorHub` | 写入 Issue 客户端信息行的产品名，也用于默认来源文案 |
| `SOURCE_LABEL` | `<APP_NAME> 应用内匿名提交` | Issue 中「来源」一节的文字 |
| `FEEDBACK_KINDS` | `bug:[反馈],node:[新节点]` | 逗号分隔的 `kind:标题前缀` 列表；请求里的 `kind` 必须命中已配置的 key；`node` key 额外要求合法 `node_url` |

复用步骤：

1. 在目标项目复制 `services/feedback-relay/worker.js`、`netlify/functions/feedback.mjs`、`netlify.toml` 与 `public/` 目录，创建独立 Netlify 站点。
2. 为目标仓库创建自己的 fine-grained token，在站点环境变量配置 `GITHUB_TOKEN` 和 `GITHUB_REPO`；按产品改 `APP_NAME`、`SOURCE_LABEL`、`FEEDBACK_KINDS`。不要把任何 token 写进客户端或仓库。
3. 客户端按下方「接口契约」提交 `kind`、`title`、`body` 和版本信息；如果目标项目需要额外字段，在 `validate` 中加白名单并在 Issue 正文模板中追加，不要把原始 JSON 直接拼进正文。
4. 部署后先用空表单和真实测试各提交一次，确认返回 `{"ok":true}` 且 Issue 出现在目标仓库；不同项目不要共用同一个中继地址和仓库，避免反馈串仓。

## 部署 Netlify Function（国内直连）

Netlify Functions v2 入口在 `netlify/functions/feedback.mjs`，复用 `worker.js` 的校验、蜜罐、去重和 GitHub 提交逻辑，不额外维护第二套业务代码。`netlify.toml` 已指定发布目录 `public` 与函数目录 `netlify/functions`。

1. 用 GitHub 登录 Netlify，在仓库的 `services/feedback-relay` 目录创建站点；或直接使用 `netlify deploy` 创建。
2. 在 GitHub 创建仅对 `mihsian77/MirrorHub` 有 `Issues: Read and write` 权限的 fine-grained token，并在站点环境变量中配置 `GITHUB_TOKEN`（Production 环境，供 Functions 使用）。不要把 token 写进仓库或部署产物。
3. 登录 Netlify 后部署：

   ```bash
   npm install -g netlify-cli
   netlify login
   cd services/feedback-relay
   netlify deploy --prod --no-build --dir public --functions netlify/functions --site <站点名或站点 ID>
   ```

   也可以通过 `NETLIFY_AUTH_TOKEN` 环境变量提供个人访问令牌。
4. 新创建的站点可能默认启用 Edge Access / 访客登录保护，匿名请求会返回 `401 Login Redirect`。在站点的访问控制里关闭访客登录保护，或调用 API 将站点 `sso_login` 设为 `false`；然后确认 `GET https://<站点域名>/v1/feedback` 返回 `405` JSON（不是 `401`）。
5. 把 `https://<站点域名>` 填进根目录 `feedback.json` 的 `relay_urls`。客户端从中性服务 `/v1/config/feedback.json` 拉取配置与签名，再按数组顺序尝试中继；`PoolRefresh.fetchUrls` 不再把中性服务地址拼到只认 GitHub URL 的镜像节点后面。

Netlify 函数内置按 IP 的单实例内存限流（5 次 / 60 秒），多实例运行时只是尽力而为，不能替代平台侧限流或最小权限 GitHub token；高滥用风险时在 Netlify 侧补充限流规则。Netlify 适配层的本地单测：

```bash
node services/feedback-relay/test-netlify.mjs
```

### 长期可用巡检与恢复

`Service Health` 工作流每小时执行 `scripts/check_service_health.py`，只发只读 GET，不创建 Issue：

- `/v1/feedback` GET 必须返回 `405` 和 `method_not_allowed` JSON，确认函数已执行且站点没有启用访客登录保护或被重定向；
- `/v1/config/feedback.json` 与 `/v1/config/feedback.sig` 必须返回 200，且配置能用客户端公钥通过 Ed25519 验签、`relay_urls` 非空。

失败时工作流标红并按 `FEISHU_WEBHOOK` 推送告警。告警后的处理顺序：

1. 先确认 `https://mirrorhub-feedback.netlify.app/v1/feedback` 的 GET 状态和站点控制台是否有函数部署失败、访问保护或额度问题；
2. 检查 Netlify Production 环境变量 `GITHUB_TOKEN`、`GITHUB_REPO` 是否存在，GitHub fine-grained token 是否过期或权限仍为 `Issues: Read and write`；
3. 重新部署 Functions 后重跑 `Service Health` 工作流，确认入口与配置签名恢复；
4. 若中继短时不可用，客户端会保留表单并允许复制内容或系统分享；不要通过把 Workers 加入 `relay_urls` 充当应急第二中继，除非已实现跨中继去重并验证国内可达性。

巡检只覆盖服务与配置读路径，不会向 GitHub 写入测试 Issue；token 是否仍可写 Issue 需在更换 token 后用一条真实反馈验证。

## 部署 Cloudflare Worker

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
7. 提交并推送根目录 `feedback.json`；健康检查工作流会自动把它和签名同步到 `client/app/src/main/assets/` 并提交 `feedback.sig`。本地改完配置先执行 `python3 scripts/sync_client_assets.py`，再跑 `python3 scripts/validate.py` 校验配置格式、assets 副本与已有签名。客户端下次打开反馈页会通过中性服务成对拉取配置与签名，验签通过后不用重新发版。

## 接口契约

`POST /v1/feedback`

请求体：

```json
{
  "kind": "bug",
  "title": "[反馈] 标题",
  "body": "切换 Wi-Fi 后任务没有继续",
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

- 成功 `200`：`{"ok":true}`（不返回 Issue 地址）
- 校验失败 `400`：`{"ok":false,"error":"..."}`
- 限流 `429`：`{"ok":false,"error":"rate_limited"}`（Worker Rate Limiting 绑定）或 `{"ok":false,"error":"upstream_rate_limited"}`（GitHub 上游限流）
- 未配置 token `503`：`{"ok":false,"error":"relay_not_configured"}`

服务端只接受 `POST`，请求体上限 64 KB；`website` 是蜜罐字段，非空直接拒绝；`request_id` 可选，只接受字母数字和 `._-`，配置 KV 后按它去重。`kind` 默认只允许 `bug` / `node`，部署时可通过 `FEEDBACK_KINDS` 配置允许的 key；`node` key 必须带合法 https `node_url`。请求体 `body` 只放用户填写的问题描述原文，Issue 的 Markdown 结构（来源、描述、节点地址、联系方式、客户端信息）由 Worker 统一组装；客户端复制和系统分享仍使用本地拼好的完整正文。服务端不会把 GitHub API 的原始错误返回给客户端。反馈配置 `feedback.json` 由健康检查工作流同步生成 Ed25519 分离签名 `feedback.sig`，客户端缺签名或验签失败时不会采用。

## 中性数据与更新入口

Netlify Function `netlify/functions/api.mjs` 还提供只读代理，避免客户端内置或请求个人仓库地址：

- `GET /v1/config/feedback.json`、`GET /v1/config/feedback.sig`：代理仓库根目录的反馈配置与签名。
- `GET /v1/data/mirrors.json`、`GET /v1/data/mirrors.sig`、`GET /v1/data/bootstrap.json`：代理节点快照与引导文件；客户端冷启动失败时用内置副本兜底。
- `GET /v1/app-release`：读取最新正式 Release 并改写资产下载地址，响应不包含 GitHub 仓库地址。
- `GET /v1/app-download/<asset>`：校验资产名后 302 到 GitHub Release 资产地址；客户端下载队列直接跟随，APK 静态内容里只保留中性入口。

服务端使用公开 GitHub API 读取 Release，不依赖 Issues token；更新元数据在函数实例内缓存 5 分钟。

## 本地校验

```bash
node services/feedback-relay/test.mjs
node services/feedback-relay/test-netlify.mjs
node services/feedback-relay/test-api.mjs
```

测试不访问真实 GitHub，覆盖方法、内容类型、蜜罐、字段校验、响应格式、可选 KV 去重、可选 Rate Limiting 绑定，以及 Netlify 适配层的 IP 映射、单实例限流和中性代理重写。
