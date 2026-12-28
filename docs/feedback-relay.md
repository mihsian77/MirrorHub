# 反馈中继

客户端「设置 → 反馈与提交」在配置了中继地址时走免登录中继提交，中继把请求写成仓库 Issue。`relay_urls` 为空时，应用会提示通道未配置，保留表单内容并改用复制或系统分享。

客户端同时读取 `feedback.json` 与 `feedback.sig`，用内置 Ed25519 数据公钥验签；缺签名、验签失败或被篡改时忽略远端配置，回退安装包内置配置。部署后把地址填入 `feedback.json` 并推送，健康检查工作流会用 `DATA_SIGNING_KEY` 自动生成或更新 `feedback.sig`，客户端验签通过后生效，不需要重新发版。

## 为什么需要中继

GitHub 新建 Issue 必须带认证。把带 `issues: write` 权限的 token 放进 APK，任何人拆包都能拿到并滥用；纯静态仓库也没有可写入口。中继只在服务端保存 token，客户端只拿到中继地址。

## 复用到其他项目

中继支持两种模式：

- **共享中继（推荐，多个项目共用同一域名）**：只部署一个 Netlify 站点，通过 `FEEDBACK_PROJECTS` 配置项目白名单；客户端请求带 `project` 标识，服务端按项目选择仓库、token、标签和文案。其他项目只需要实现客户端协议，不再单独部署站点或登录平台。
- **独立站点（强隔离备选）**：复制 `services/feedback-relay/worker.js`、`netlify/functions/feedback.mjs`、`netlify/functions/feedback-health.mjs`、`netlify.toml` 与 `public/` 目录，创建独立 Netlify 站点，用旧版单仓库变量配置。适合需要单独域名或独立故障域的项目。

### 共享中继配置

MirrorHub 自身的 `project` 是 `mirrorhub`，兼容旧客户端未传 `project` 的请求，继续读取以下原有环境变量：

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `GITHUB_REPO` | `mihsian77/MirrorHub` | 默认项目 `mirrorhub` 的接收仓库，必须是 `owner/repo` |
| `GITHUB_TOKEN` | 无 | 仅对默认仓库有 `Issues: Read and write` 权限的 fine-grained token |
| `ISSUE_LABELS` | 空 | 可选，最多 3 个逗号分隔的标签 |
| `APP_NAME` | `MirrorHub` | 写入 Issue 客户端信息行的产品名 |
| `SOURCE_LABEL` | `<APP_NAME> 应用内反馈` | Issue 中「来源」一节的文字 |
| `FEEDBACK_KINDS` | `bug:[反馈],node:[新节点]` | 逗号分隔的 `kind:标题前缀` 列表；请求里的 `kind` 必须命中已配置的 key；`node` key 额外要求合法 `node_url` |
| `FEEDBACK_MAX_PER_HOUR` | `10` | 每个项目每小时最多由中继创建的 Issue 数；正整数，非法值回退默认值 |
| `FEEDBACK_MAX_PER_DAY` | `30` | 每个项目近 24 小时最多由中继创建的 Issue 数；正整数，非法值回退默认值 |
| `FEEDBACK_EXPECTED_PROJECTS` | 空 | 可选，逗号分隔的项目标识；写路径健康检查要求这些项目都出现在配置里，缺失时返回 `503` 并标记 `project_missing`，避免环境变量误删后巡检仍显示正常 |

其他项目配置在 `FEEDBACK_PROJECTS`（JSON 对象，键为小写项目标识，不能使用保留的 `mirrorhub`）：

```json
{
  "emubox": {
    "repo": "owner/Emubox",
    "token_env": "GITHUB_TOKEN_EMUBOX",
    "app_name": "EmuBox",
    "source_label": "EmuBox 应用内反馈",
    "kinds": {
      "bug": "[反馈]",
      "suggestion": "[建议]"
    },
    "labels": ["feedback"],
    "kind_labels": {
      "bug": "bug",
      "suggestion": "enhancement"
    }
  }
}
```

字段说明：

| 字段 | 必填 | 说明 |
|---|---|---|
| `repo` | 是 | 接收 Issue 的仓库 `owner/repo`，只能是服务端白名单内的仓库 |
| `token_env` | 是 | 保存该仓库 fine-grained token 的环境变量名（大写字母、数字、下划线），不能与 `GITHUB_TOKEN` 或其他项目重复，也不能占用 `HEALTH_CHECK_TOKEN`、`GITHUB_REPO`、`FEEDBACK_*` 等平台保留变量；变量值可以是仅授权该项目仓库的独立 token，也可以是覆盖多个目标仓库的共享长期 token（当前共享站即复用同一长期 token），后续拆分无需改代码 |
| `app_name` | 否 | 客户端信息行的产品名，默认使用项目标识 |
| `source_label` | 否 | Issue「来源」文字，默认 `<app_name> 应用内反馈` |
| `kinds` | 否 | `kind: 标题前缀` 对象或 `kind:前缀` 逗号字符串；默认 `bug:[反馈],node:[新节点]`；请求 `kind` 必须命中 |
| `labels` | 否 | 字符串或数组，所有类型共用的 Issue 标签，最多 3 个 |
| `kind_labels` | 否 | 按 `kind` 映射标签的对象，值为字符串或数组；与 `labels` 合并去重后最多 3 个 |

部署时在站点环境变量中配置 `FEEDBACK_PROJECTS`，并为每个 `token_env` 配置对应的 fine-grained token 值（至少给目标仓库 `Issues: Read and write`，私有仓库同样适用）。多个项目可复用同一枚覆盖这些目标仓库的长期 token，也可按项目拆分成独立 token；这两种方式只影响站点环境变量，不改代码。另配置 `HEALTH_CHECK_TOKEN` 供写路径巡检使用；不要把任何 token 写进客户端、仓库或构建产物。

### GitHub 原生登录中继（OAuth App）

`netlify/functions/oauth.mjs` 提供标准 GitHub OAuth 网页授权的 token 换取与续期，客户端不持有 Client Secret：

- `POST /v1/oauth/github/exchange`：客户端提交 `code`、`redirect_uri`、`code_verifier`；中继使用服务端保存的 `client_id` / `client_secret` 向 GitHub `https://github.com/login/oauth/access_token` 换取 token。
- `POST /v1/oauth/github/refresh`：客户端提交 `refresh_token`；中继带 `grant_type=refresh_token` 换新的 access token 与轮换后的 refresh token。

站点环境变量：

| 环境变量 | 说明 |
|---|---|
| `GITHUB_OAUTH_CLIENT_ID` | GitHub OAuth App 的公开 Client ID，与客户端 `GitHubOAuth.CLIENT_ID` 一致 |
| `GITHUB_OAUTH_CLIENT_SECRET` | GitHub OAuth App 的 Client Secret，只配置在 Netlify 生产环境，不进入客户端、仓库或构建产物 |

GitHub OAuth App 的 Authorization callback URL 填写 `com.mirrorhub.android://oauth/github/callback`（与客户端 `GitHubOAuth.CALLBACK_URI` 一致）；不需要启用 Device Flow。客户端请求 `public_repo offline_access`；`public_repo` 用于公开仓库星标，GitHub 没有更细的星标 scope，`offline_access` 让新 OAuth App 返回可续期的 refresh token（新应用 access token 默认有有效期）。

中继只做白名单 JSON 转发：不写请求日志、不保存 token；按客户端 IP 限制 10 次 / 60 秒，请求体上限 8 KB，只接受 `application/json`，`redirect_uri` 固定校验，错误响应不回传 GitHub 原始错误描述或 Client Secret。中继不可用时客户端只提示登录服务暂不可用，不会退回明文或手动 token 流程。

### 项目接入步骤

1. 由中继管理员把项目标识、仓库、允许的 `kind` 和 `token_env` 加入共享站点的 `FEEDBACK_PROJECTS`，配置对应 token 并重新部署。
2. 客户端按下方「接口契约」提交 `project`、`kind`、`title`、`body` 和版本信息；`project` 必须是白名单内的标识。项目特有的渠道变体、游戏名等字段由客户端整理进 `body`，不要把原始 JSON 直接拼进正文。
3. 客户端保留复制/系统分享兜底；中继地址和签名配置仍按各项目的 `feedback.json` / `feedback.sig` 管理，或直接内置在客户端，但不要内置 token。
4. 项目登记后用一条测试反馈确认返回 `{"ok":true}` 且 Issue 出现在对应仓库；不同项目不能把 `project` 写成同一个值，也不能把其他项目的反馈发到 MirrorHub 仓库。
5. 独立部署时只需要改部署环境变量：`GITHUB_REPO`、`GITHUB_TOKEN`、`ISSUE_LABELS`、`APP_NAME`、`SOURCE_LABEL`、`FEEDBACK_KINDS`，不需要改 `worker.js`。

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
4. 新创建的站点可能默认启用 Edge Access / 访客登录保护，未认证请求会返回 `401 Login Redirect`。在站点的访问控制里关闭访客登录保护，或调用 API 将站点 `sso_login` 设为 `false`；然后确认 `GET https://<站点域名>/v1/feedback` 返回 `405` JSON（不是 `401`）。
5. 把 `https://<站点域名>` 填进根目录 `feedback.json` 的 `relay_urls`。客户端从中性服务 `/v1/config/feedback.json` 拉取配置与签名，再按数组顺序尝试中继；`PoolRefresh.fetchUrls` 不再把中性服务地址拼到只认 GitHub URL 的镜像节点后面。
6. 共享中继还需要配置 `FEEDBACK_PROJECTS` 与各项目 `token_env` 对应环境变量；只配置了 `GITHUB_TOKEN` 时其他项目会因缺少项目级 token 返回 `503 relay_not_configured`，不会回退使用 MirrorHub token。
7. 配置 `HEALTH_CHECK_TOKEN`（Netlify 生产环境与 GitHub Actions Secret 使用同一个随机值），用于 `/v1/health/feedback` 写路径巡检；不要把该值写入仓库。
8. 共享站点建议同时配置 `FEEDBACK_EXPECTED_PROJECTS`（例如 `mirrorhub,emubox,droiddeck-zh,hoshigal,moonlator`），让健康检查能发现白名单配置被误删或漏项；非敏感配置，可直接放在 Netlify 环境变量。客户端 `scripts/check_service_health.py` 默认内置这 5 个项目并按返回清单核对，缺失即失败，不依赖服务端该变量是否存在；可用 `--expected-projects` 覆盖。

`feedback.mjs` 导出 Netlify 代码级限流规则：`/v1/feedback` 每个域名+IP 每 60 秒最多 5 次请求，由平台在函数前执行，超出返回 HTTP 429；Netlify 平台计数有最多约 10 秒延迟，且所有套餐都支持这种代码规则（UI 高级规则需要 Enterprise 高性能边缘）。函数内内存限流继续保留作第二层；适配层始终用 Netlify 注入的 `x-nf-client-connection-ip` 覆盖 `CF-Connecting-IP`，不信任客户端传入的 `CF-Connecting-IP` 或 `X-Forwarded-For`。平台按 IP 限流不能阻止分布式来源刷量，因此中继在 GitHub 侧再加一层项目级防刷：

- 每条由中继创建的 Issue 末尾附加隐藏元数据标记（`request_id` 和基于标题/正文的 SHA-256 内容哈希）；提交前用同一项目 token 按创建时间倒序分页列出该仓库近 24 小时 Issue（每页 100 条、最多 10 页，遇到 24 小时前记录即停止），扫描带标记的记录，不需要额外的 KV 或数据库。
- 同一项目内，相同 `request_id` 或相同内容哈希在 24 小时内视为重复提交，直接返回 `200 {"ok":true}`，不重复建 Issue；人工创建的 Issue、PR 和超过 24 小时记录不计入。
- 每个项目默认每小时最多创建 10 条、每 24 小时最多 30 条（可用 `FEEDBACK_MAX_PER_HOUR`、`FEEDBACK_MAX_PER_DAY` 调整），超限返回 `429 {"ok":false,"error":"rate_limited"}`。
- 列表接口超时、非 2xx 或返回异常时返回 `503 {"ok":false,"error":"guard_unavailable"}`，不放行提交，避免上游异常期间绕过防刷配额；同一函数实例内按项目串行执行“查重/配额检查 + 创建 Issue”，跨实例并发仍可能略微超过配额，由平台侧 IP 限流和 GitHub token 最小权限兜底。隐藏标记只包含随机 `request_id` 与不可逆内容哈希，不包含额外个人信息。
- Issue 标题中的 `@` 提及插入不可见断词符；用户填写的正文、节点地址、联系方式和客户端版本字段按 Markdown 纯文本中和：转义 HTML、链接/图片、标题、引用、列表与表格语法，并给非邮箱的 `@` 插入不可见断词符，避免借 Issue 正文触发 @ 提醒或伪造结构；Issue 各节标题由服务端单独组装。

Netlify 适配层的本地单测：

```bash
node services/feedback-relay/test-netlify.mjs
```

### 长期可用巡检与恢复

`Service Health` 工作流每小时执行 `scripts/check_service_health.py`：

- `/v1/feedback` GET 必须返回 `405` 和 `method_not_allowed` JSON，确认函数已执行且站点没有启用访客登录保护或被重定向；
- `/v1/config/feedback.json` 与 `/v1/config/feedback.sig` 必须返回 200，且配置能用客户端公钥通过 Ed25519 验签、`relay_urls` 非空；
- 配置了 `HEALTH_CHECK_TOKEN` 时，脚本带 `Authorization: Bearer` 调用 `/v1/health/feedback`；服务端对每个白名单项目使用空标题 `POST /repos/{repo}/issues` 探针，期望 GitHub 返回 422，验证 token 有效且具备 Issues 写权限，不创建 Issue；脚本默认校验 `mirrorhub`、`emubox`、`droiddeck-zh`、`hoshigal`、`moonlator` 均在返回清单中且均正常。

`HEALTH_CHECK_TOKEN` 需要同时配置在 Netlify 生产环境和 GitHub Actions Secret 中；缺失或与 Netlify 不一致时巡检会失败。失败时工作流标红并按 `FEISHU_WEBHOOK` 推送告警。告警后的处理顺序：

1. 先确认 `https://mirrorhub-feedback.netlify.app/v1/feedback` 的 GET 状态和站点控制台是否有函数部署失败、访问保护或额度问题；
2. 检查 Netlify Production 环境变量 `GITHUB_TOKEN`、`GITHUB_REPO`、`FEEDBACK_PROJECTS`、各项目 token 变量与 `HEALTH_CHECK_TOKEN` 是否存在，GitHub fine-grained token 是否过期或权限仍为 `Issues: Read and write`；
3. 重新部署 Functions 后重跑 `Service Health` 工作流，确认入口、配置签名和写路径巡检恢复；
4. 若中继短时不可用，客户端会保留表单并允许复制内容或系统分享；不要通过把 Workers 加入 `relay_urls` 充当应急第二中继，除非已实现跨中继去重并验证国内可达性。

巡检的写路径探针不会创建 Issue；若需要验证最终 Issue 内容与标签，仍应在更换 token 后用一条真实反馈做人工抽检。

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
  "project": "mirrorhub",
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

`project` 可选但新项目必须显式传入；省略时按 `mirrorhub` 处理以兼容旧客户端。非白名单、非法格式或大小写归一化后不存在的项目返回 `400 invalid_project`。

响应：

- 成功 `200`：`{"ok":true}`（不返回 Issue 地址；24 小时内重复提交也返回 `200`，不会重复创建 Issue）
- 校验失败 `400`：`{"ok":false,"error":"..."}`（含 `invalid_project`、`invalid_kind`、`title_required` 等）
- 限流 `429`：`{"ok":false,"error":"rate_limited"}`（平台/函数限流或项目小时/日配额超限）或 `{"ok":false,"error":"upstream_rate_limited"}`（GitHub 上游限流）
- `guard_unavailable` `503`：`{"ok":false,"error":"guard_unavailable"}`（防刷列表接口异常或超时，暂停受理新反馈）
- 未配置项目 token 或配置损坏 `503`：`{"ok":false,"error":"relay_not_configured"}`

服务端只接受 `POST`，请求体上限 64 KB；`website` 是蜜罐字段，非空直接拒绝；`request_id` 可选，只接受字母数字和 `._-`。配置 KV 时按 `project + request_id` 去重；未配置 KV 时（包括当前 Netlify 共享部署）服务端通过 Issue 隐藏标记分页扫描近 24 小时记录做内容与请求号去重，并执行项目级小时/日配额。`kind` 默认只允许 `bug` / `node`，共享项目可通过 `FEEDBACK_PROJECTS` 的 `kinds` 配置允许的 key；`node` key 必须带合法 https `node_url`。请求体 `body` 只放用户填写的问题描述原文，服务端统一规范化换行、去除控制字符和零宽/双向控制字符并把连续空行折叠为最多一空行，不做敏感词过滤；用户字段在写入 Issue 前统一做 Markdown 中和（HTML、链接/图片、块级结构、`@` 提醒与自动链接），Issue 的 Markdown 结构（来源、描述、节点地址、联系方式、客户端信息）由 Worker 统一组装，末尾追加隐藏防刷标记；客户端复制和系统分享仍使用本地拼好的完整正文。服务端不会把 GitHub API 的原始错误返回给客户端。反馈配置 `feedback.json` 由健康检查工作流同步生成 Ed25519 分离签名 `feedback.sig`，客户端缺签名或验签失败时不会采用。

## 写路径健康检查

`GET /v1/health/feedback` 需要请求头 `Authorization: Bearer <HEALTH_CHECK_TOKEN>`，用于确认所有白名单项目的 GitHub token 仍具备 Issues 写权限：

- 未配置 `HEALTH_CHECK_TOKEN` 返回 `503 {"ok":false,"error":"health_not_configured"}`；
- 密钥缺失或不匹配返回 `401 {"ok":false,"error":"unauthorized"}`；
- 全部项目正常返回 `200 {"ok":true,"projects":[{"project":"mirrorhub","ok":true}, ...]}`；
- 任一项目 token 缺失、无效、无权限或仓库不可访问返回 `503 {"ok":false,"projects":[...]}`，错误字段只包含项目标识和通用错误码，不返回仓库名或 token；
- 配置了 `FEEDBACK_EXPECTED_PROJECTS` 但白名单缺少其中某个项目时返回 `503`，对应项目错误码为 `project_missing`。

服务端探测使用 `POST /repos/{repo}/issues` 空标题请求，预期 GitHub 返回 `422`（校验失败，不创建 Issue）；`401` 表示 token 无效，`403/429` 表示无权限或上游限流，`404` 表示仓库不可访问。

### 隐私边界

- 客户端只发送用户填写的反馈内容、可选联系方式、应用版本/构建号、Android API、ABI、可选节点地址和一次提交的随机 `request_id`；不发送账号、设备唯一标识，也不自动上传日志。
- 中继应用逻辑不写请求日志、不把客户端 IP 写入数据库；Netlify 平台为连接建立、防滥用和按 IP 限流会处理访问者 IP，平台基础设施日志可能保留基础请求元数据。
- 可选联系方式会随反馈写入目标仓库的 GitHub Issue，可见范围取决于目标仓库权限；如果仓库公开，反馈正文和联系方式也会公开。客户端提交页、设置页与接入文案已提醒用户不要填写密码、token、身份证等敏感信息。

## 中性数据与更新入口

Netlify Function `netlify/functions/api.mjs` 还提供只读代理，避免客户端内置或请求个人仓库地址：

- `GET /v1/config/feedback.json`、`GET /v1/config/feedback.sig`：代理仓库根目录的反馈配置与签名。
- `GET /v1/data/mirrors.json`、`GET /v1/data/mirrors.sig`、`GET /v1/data/bootstrap.json`：代理节点快照与引导文件；客户端冷启动失败时用内置副本兜底。
- `GET /v1/app-release`：读取最新正式 Release 并改写资产下载地址，响应不包含 GitHub 仓库地址；Release 名称与正文中指向个人仓库的 GitHub 链接会替换为 `[已隐藏]`。
- `GET /v1/app-download/<asset>`：校验资产名后 302 到 GitHub Release 资产地址；客户端下载队列直接跟随，APK 静态内容里只保留中性入口。

服务端使用公开 GitHub API 读取 Release，不依赖 Issues token；更新元数据在函数实例内缓存 5 分钟。

## 本地校验

```bash
node services/feedback-relay/test.mjs
node services/feedback-relay/test-netlify.mjs
node services/feedback-relay/test-api.mjs
```

测试不访问真实 GitHub，覆盖方法、内容类型、蜜罐、字段校验、正文格式归一化、Markdown 中和、GitHub Issue 标记分页去重与项目配额、列表异常 fail-closed、同实例并发串行化、可选 KV 去重、可选 Rate Limiting 绑定、Netlify 平台限流配置、项目写路径健康检查，以及 Netlify 适配层的 IP 映射、单实例限流和中性代理重写。
