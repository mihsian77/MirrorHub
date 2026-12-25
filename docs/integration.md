# MirrorHub 接入规范

其他项目接入 MirrorHub 只需 3 步：拉取配置 → 过滤在线节点 → 选最快的拼接 URL。

## ⚠️ 使用条款（必读）

MirrorHub 节点数据采用 **MIT 协议**开源，欢迎自由接入使用，但需遵守以下条款：

1. **来源声明**：使用 MirrorHub 节点数据的产品，必须在设置/关于等用户可见的 UI 中显示来源声明，例如"节点由 MirrorHub 提供"并附仓库链接。
2. **禁止冒充**：不得将 MirrorHub 节点库冒充为自有节点库，不得移除数据中的 `source` / `attribution_required` 字段。
3. **二次分发**：基于 MirrorHub 数据二次分发或修改时，需保留 MIT 协议和版权声明。
4. **登记**：接入后欢迎提 PR 在 README 的「接入项目」一节补一行，方便其他项目参考。

`active-nodes.json` 中已嵌入 `attribution_required: true` 字段，请接入方读取该字段并在 UI 中显示 `attribution_text`。

---

## 0. 冷启动（连不上 GitHub 时）

如果运行环境连 raw.githubusercontent.com 都打不开（国内常见），直接拉 `mirrors.json` 会卡在第一步。
先取 `bootstrap.json` —— 几 KB，只放最稳的若干条通用代理：

```
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/bootstrap.json
```

拿到后按 `latency_ms` 升序，用节点自己的 `url_template` 拼 `fetch_path`（即 mirrors.json 的地址）
逐条尝试，单条超时或内容不符就换下一条。全部失败再回退到你打包时内置的数据快照。

**不要把 bootstrap 当成节点清单来用**：它只有几条，作用是帮你拿到完整数据；也不要假设直连 GitHub 可用。

对外三份节点清单（`active-nodes.json`、`mirrors.json`、`bootstrap.json`）只收录 `scripts/domain_allowlist.json` 白名单注册域内的节点。巡检自动发现的陌生域名不会进入这些清单；新公益镜像接入需先在白名单登记。维护者明确要求不再收录的域名记在 `scripts/domain_blocklist.json`，同步和生成阶段都会跳过。`nodes.json` / `pending.json` 保留完整节点目录（不含 opt-out 域名），方便调整名单后重新生成。

## 1. 配置文件地址

### 推荐：active-nodes.json（一键接入）

只包含通过内容校验的在线节点，按单轮输出上限截断并按注册域分散；分段校验通过的排前，伪 Range 节点不会进入此清单，同组内按真实延迟排序。实际条数见返回体里的 `total_online`，每轮巡检自动更新。**只做下载、不区分能力的项目拉这一个就够了。**

这个列表只收**通用前缀代理**（`域名 + 原始 GitHub URL` 拼法），所以直接用 `contract` 里的模板拼就行。URL 形态不同的节点（jsDelivr 那类 CDN 直连）不在这里，见下面的 `mirrors.json`。

```
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/active-nodes.json
```

返回格式：
```json
{
  "source": "MirrorHub",
  "source_url": "https://mirrorhub-feedback.netlify.app",
  "license": "MIT",
  "attribution_required": true,
  "attribution_text": "节点由 MirrorHub 提供",
  "attribution_url": "https://mirrorhub-feedback.netlify.app",
  "usage_policy": "...",
  "updated_at": "<本轮巡检时间>",
  "schema_version": "1",
  "contract": {
    "raw": "{node}/https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}",
    "release": "{node}/https://github.com/{owner}/{repo}/releases/download/{tag}/{file}",
    "clone": "git clone {node}/https://github.com/{owner}/{repo}.git",
    "api": "{node}/https://api.github.com/{path}"
  },
  "total_online": "<在线节点数>",
  "nodes": [
    {"id": "gh-llkk-cc", "name": "Gh", "domain": "gh.llkk.cc", "apex": "gh.llkk.cc", "category": "universal_proxy",
     "latency_ms": 250, "bandwidth_mbps": null, "capabilities": ["raw", "release", "clone"], "verified": true,
     "range_ok": true, "release_range_ok": true,
     "last_verified_at": "2026-12-21T11:40:00Z",
     "verification_evidence": {"url": "https://gh.llkk.cc/https://raw.githubusercontent.com/octocat/Hello-World/master/README",
                               "http_status": 200, "content_matched": true, "checked_at": "2026-12-21T11:40:00Z"},
     "success_rate": 0.96, "checks_total": 25, "failure_reasons": {"net_error": 1}}
  ]
}
```

### 按能力挑节点：mirrors.json（多形态客户端用）

`active-nodes.json` 只给最快的几条；如果客户端需要按能力区分（下载器只要 release、浏览器扩展只要 raw、命令行工具只要 clone），拉 `mirrors.json`：

```
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json
```

```json
{
  "schema_version": "1",
  "updated_at": "...",
  "attribution_required": true,
  "attribution_text": "节点由 MirrorHub 提供",
  "attribution_url": "https://mirrorhub-feedback.netlify.app",
  "contract": {
    "raw": "{node}/https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}",
    "release": "{node}/https://github.com/{owner}/{repo}/releases/download/{tag}/{file}",
    "clone": "git clone {node}/https://github.com/{owner}/{repo}.git",
    "api": "{node}/https://api.github.com/{path}"
  },
  "count": "<节点总数>",
  "by_capability": {"raw": "<n>", "release": "<n>", "clone": "<n>", "api": "<n>"},
  "nodes": [
    {"id": "gh-proxy-com", "url": "https://gh-proxy.com", "domain": "gh-proxy.com", "apex": "gh-proxy.com",
     "category": "universal_proxy", "latency_ms": 900,
     "bandwidth_mbps": 0.19, "capabilities": ["clone", "raw", "release"], "range_ok": true, "release_range_ok": true,
     "url_template": "{node_url}/{github_url}",
     "last_verified_at": "2026-12-21T11:40:00Z",
     "verification_evidence": {"url": "https://gh-proxy.com/https://raw.githubusercontent.com/octocat/Hello-World/master/README",
                               "http_status": 200, "content_matched": true, "checked_at": "2026-12-21T11:40:00Z"},
     "success_rate": 0.96, "checks_total": 25, "failure_reasons": {"net_error": 1}},
    {"id": "jsdelivr-cdn", "url": "https://cdn.jsdelivr.net", "domain": "cdn.jsdelivr.net",
     "category": "cdn_raw", "latency_ms": 100, "bandwidth_mbps": null, "capabilities": ["raw"],
     "url_template": "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}",
     "last_verified_at": "2026-12-21T11:40:00Z",
     "verification_evidence": {"url": "https://cdn.jsdelivr.net/gh/octocat/Hello-World@master/README",
                               "http_status": 200, "content_matched": true, "checked_at": "2026-12-21T11:40:00Z"},
     "success_rate": 0.92, "checks_total": 25, "failure_reasons": {"net_error": 2}}
  ]
}
```

**每个节点都带 `url_template`：有它就按它拼，别套 `contract` 里的通用模板。** 两者占位符不同——节点模板用 `{node_url}`（节点地址）和 `{owner}` / `{repo}` / `{ref}` / `{path}` / `{github_url}`，通用模板用 `{node}`。模板自己写了 `https://` 前缀的，`{node_url}` 只填域名，否则填完整 url。

两个对外文件都带 `attribution_required` / `attribution_text`：接入方需要在设置或关于页显示这段文字，字段本身是必现的。

`capabilities` 是在巡检里实测出来的，不是节点自己声明：raw / release / clone / api 四类分别用固定样本打过一次。**拿到列表后按自己需要的那个能力过滤，别假设 universal_proxy 一定全支持。**

### 校验清单签名（防节点池投毒）

`active-nodes.json` 与 `mirrors.json` 各有同目录的分离签名文件，签名对象是对应 JSON 的原始字节：

| 清单 | 签名文件 | 说明 |
|------|----------|------|
| `active-nodes.json` | `active-nodes.sig` | 外部接入方用 |
| `mirrors.json` | `mirrors.sig` | 多形态客户端（含 MirrorHub App）用 |

- 算法：Ed25519；`.sig` 内容是 64 字节签名的 Base64 文本（末尾带换行）。
- 公钥（32 字节 Raw 公钥的 Base64）：`AZa3BeVVwumqkH5UztaF26bBNubH02t4SBAdMef3HYg=`
- 验签失败或缺少签名时拒绝整份清单并回退到手头可信快照，不要把内容交给下载器；`bootstrap.json` 只用于冷启动引导，拿到 `mirrors.json` 后仍要验签。
- 平台元数据同样登记了公钥与签名映射，见 `platforms/github/platform.json` 的 `data_signing`。

### 完整数据（高级用法）

```
# 能力矩阵：校验通过的节点 + 各自支持哪几类 URL 形态
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json

# 全部节点列表（含离线/不稳定，手动+自动维护）
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/nodes.json

# 健康状态（每6小时自动更新，含延迟历史）
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/status.json

# 待验证节点（新发现的，未测速）
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/pending.json

# 已失效节点历史档案
https://raw.githubusercontent.com/mihsian77/MirrorHub/main/graveyard.json
```

建议缓存 active-nodes.json / mirrors.json 一个巡检周期以上，status.json 同理，避免频繁请求。

## 2. 节点分类

| 分类 | 用途 | URL 模板 |
|------|------|---------|
| `universal_proxy` | 通用，支持 release/archive/blob/raw/clone | `https://{domain}/{github_url}` |
| `web_mirror` | GitHub 网页镜像，可浏览 | `https://{domain}/{path}` |
| `clone_specialized` | 仅 git clone | `https://{domain}/github.com/{owner}/{repo}.git` |
| `cdn_raw` | 仅 raw/blob 小文件，不支持 release | `https://{domain}/gh/{owner}/{repo}@{ref}/{path}` |

## 3. 选节点逻辑

```
1. 拉取 active-nodes.json（只要下载）或 mirrors.json（要按能力区分）
2. 检查 attribution_required，在 UI 中显示 attribution_text
3. 节点带 url_template 的按它拼（`{node_url}` 是节点地址），不带的才套 contract 默认模板
4. 需要特定能力时先按 capabilities 过滤；需要分段下载时优先 range_ok=true，避开 range_ok=false
5. nodes 数组先按分段结论（range_ok=true 优先、未测其次）与 latency_ms 排序，再按注册域（apex）分散；同域子域共享后端，取候选时不要只按数组前几条全压在一个域上
6. 下载时让直连同场参与首连竞速，优先选响应快且 Range 总长与预期一致的线路；镜像并不天然优先于直连
7. 候选失败自动切换；续传响应 Content-Range 总长与已知文件大小不符时只换节点，不要丢弃已有 `.part`
```

失败切换的判定不要只看 HTTP 状态码：镜像站返回落地页、软 404 也是 200；伪造 `Content-Range` 总长也会返回 206。至少核对响应体与分段区间/总长，否则换下一个。

### 数据契约版本

当前 `schema_version` 为 `1`，`active-nodes.json`、`mirrors.json`、`bootstrap.json` 均带该字段。小版本内只做向后兼容的字段追加，不删除、不改名、不改已有字段语义；出现不兼容改动才升版本号。接入方解析时建议忽略未知字段、把缺失的可选字段当默认值处理，并在 `schema_version` 主版本不认识时回退到自身内置快照。

`active-nodes.json` 与 `mirrors.json` 的节点还带体检字段：`last_verified_at`（最近一次内容校验通过时间）、`verification_evidence`（样本 URL、HTTP 状态、内容匹配结果与时间）、`success_rate`（从启用统计起的累计成功率）、`checks_total`（累计检查次数）、`failure_reasons`（失败原因计数），以及 `range_ok` / `range_error` / `release_range_ok` / `release_range_error`（固定样本的分段校验结论与原因）。字段是兼容追加，旧快照可能没有；详细口径见 [node-format.md](node-format.md)。

## 4. 拼接下载 URL 示例

**Release 附件下载（通用代理）：**
```
原始: https://github.com/owner/repo/releases/download/v1.0/file.zip
加速: https://gh-proxy.com/https://github.com/owner/repo/releases/download/v1.0/file.zip
```

**Raw 文件下载（CDN Raw）：**
```
原始: https://raw.githubusercontent.com/owner/repo/main/file.json
加速: https://cdn.jsdelivr.net/gh/owner/repo@main/file.json
```

**Git Clone（Clone 专用）：**
```
原始: git clone https://github.com/owner/repo.git
加速: git clone https://gitclone.com/github.com/owner/repo.git
```

## 5. 来源声明实现示例

接入方应在设置页面或关于页面显示来源声明。以下是各语言的最小实现：

**Kotlin（Android）：**
```kotlin
// 拉取节点配置时读取来源声明
val config = JSONObject(response.body!!.string())
if (config.optBoolean("attribution_required")) {
    val text = config.optString("attribution_text", "节点由 MirrorHub 提供")
    val url = config.optString("attribution_url", "https://github.com/mihsian77/MirrorHub")
    // 在设置页显示：text + 点击跳转 url
}
```

**Python：**
```python
config = requests.get(ACTIVE_NODES_URL).json()
if config.get("attribution_required"):
    print(f"{config['attribution_text']}: {config['attribution_url']}")
```

## 6. 注意事项

- 公益节点可能随时失效，务必实现失败自动切换
- CDN Raw 节点不支持大文件（>50MB）和 release 附件
- 网页镜像节点可能不支持 API 调用，`capabilities` 为空的节点只能当网页浏览用
- 建议本地缓存节点列表，不要每次下载都重新拉取
- 新节点先在 pending.json 中，测速成功后自动进入 nodes.json
- **请务必在 UI 中保留 MirrorHub 来源声明**

## 7. 接入片段（最小示例）

下面的节点地址只演示拼接格式；实际使用时从 `active-nodes.json` 或 `mirrors.json` 读取，并按 `capabilities` 过滤。

**shell：前缀下载 raw / release 文件**

```bash
# 通用前缀节点：命令行参数是一整条 GitHub URL
GH_MIRROR="https://gh-proxy.com"   # 换成清单里支持 raw 或 release 的节点
curl -fL "$GH_MIRROR/https://raw.githubusercontent.com/owner/repo/main/README.md" -o README.md

# Release 附件同样按原始 GitHub URL 拼接
curl -fL "$GH_MIRROR/https://github.com/owner/repo/releases/download/v1.0/app.apk" -o app.apk
```

**git：把 github.com 的克隆地址临时改走支持 clone 的节点**

```bash
# 只对需要加速的仓库使用，节点必须支持 clone
git config --global url."https://gh-proxy.com/https://github.com/".insteadOf "https://github.com/"
git clone https://github.com/owner/repo.git
# 还原
git config --global --unset url."https://gh-proxy.com/https://github.com/".insteadOf
```

如果节点模板不是 `{node}/https://github.com/...`（例如 `cdn_raw` 节点），按 `url_template` 或 `contract` 里的格式拼，不要套用上面的前缀写法。

**Python：按能力选节点，失败自动切下一个**

```python
import json, urllib.request

SOURCE = "https://raw.githubusercontent.com/mihsian77/MirrorHub/main/active-nodes.json"
owner, repo, ref, path = "owner", "repo", "main", "README.md"
raw_url = f"https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}"

config = json.load(urllib.request.urlopen(SOURCE))
if config.get("attribution_required"):
    print(config["attribution_text"], config["attribution_url"])  # 接入方应在可见 UI 展示

template = config["contract"]["raw"]  # {node}/https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}
nodes = [n for n in config["nodes"] if "raw" in (n.get("capabilities") or [])]

def mirror_url(node):
    return (template.replace("{node}", "https://" + node["domain"])
            .replace("{owner}", owner).replace("{repo}", repo)
            .replace("{ref}", ref).replace("{path}", path))

urls = [mirror_url(n) for n in nodes] + [raw_url]

for url in urls:
    try:
        data = urllib.request.urlopen(url, timeout=10).read()
        if data:  # 真实接入还要校验文件头、大小或摘要，不能只看 HTTP 200
            break
    except Exception:
        continue
else:
    raise RuntimeError("所有节点和直连都失败")
```

完整客户端还会在下载器内检查内容、Range 续传和 SHA-256，并记录节点失败路线；上面的片段只用于把节点清单接进已有下载流程。
