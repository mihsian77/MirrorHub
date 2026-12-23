# 匿名反馈中继

客户端「设置 → 反馈与提交」在配置了中继地址时走匿名中继提交，中继把请求写成仓库 Issue。当前仓库根目录 `feedback.json` 的 `relay_urls` 为空，尚未部署中继；此时应用会提示通道未配置，保留表单内容并改用复制、系统分享或 GitHub 网页提交。部署后把地址填入 `feedback.json` 即生效，不需要重新发版。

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

4. 在 Worker 的控制台或 Cloudflare Dashboard 给路由加一条速率限制规则（例如每 IP 每分钟 5 次），避免被刷 Issue。
5. 把部署后的 https 地址填进仓库根目录 `feedback.json`：

   ```json
   {
     "relay_urls": ["https://你的-worker地址.workers.dev"]
   }
   ```

   有国内可直连的反向代理或自建服务时，按返回顺序填多个地址即可，客户端会依次重试。地址只允许 https。
6. 提交 `feedback.json`。客户端下次打开反馈页会通过镜像候选拉取新配置，不用重新发版。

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
  "website": ""
}
```

响应：

- 成功 `200`：`{"ok":true,"issue_url":"https://github.com/mihsian77/MirrorHub/issues/123"}`
- 校验失败 `400`：`{"ok":false,"error":"..."}`
- 限流 `429`：`{"ok":false,"error":"too_many_requests"}`
- 未配置 token `503`：`{"ok":false,"error":"relay_not_configured"}`

服务端只接受 `POST`，请求体上限 64 KB；`website` 是蜜罐字段，非空直接拒绝。`kind` 只允许 `bug` / `node`；`node` 类型必须带合法 https `node_url`。服务端不会把 GitHub API 的原始错误返回给客户端。

## 本地校验

```bash
node services/feedback-relay/test.mjs
```

测试不访问真实 GitHub，覆盖方法、内容类型、蜜罐、字段校验和响应格式。
