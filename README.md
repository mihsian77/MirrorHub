<p align="center">
  <img src="assets/icon/icon-256.png" width="104" height="104" alt="MirrorHub">
</p>

<h1 align="center">MirrorHub</h1>

<p align="center">GitHub 加速节点池：巡检脚本自动发现、校验内容、测速，输出可以直接接入的 JSON。</p>

<p align="center">
  <a href="https://mihsian77.github.io/MirrorHub/">网页版</a> ·
  <a href="mirrors.json">mirrors.json</a> ·
  <a href="active-nodes.json">active-nodes.json</a> ·
  <a href="docs/node-format.md">接入说明</a> ·
  <a href="client/">Android 客户端</a>
</p>

> 🌐 网页版可以贴链接直接生成加速地址、看节点看板、按仓库拉近期产物：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-21T14:20:09Z**，定时刷新。当前 ✅ **74** 通过校验 / ⚠️ **14** 不稳定 / ⚰️ **5436** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **89 个节点**，4 大分类，榜单内节点均通过内容校验
- **能力矩阵**：[mirrors.json](mirrors.json) 逐个标出节点支持 raw / release / clone / api 里哪几类，都是巡检实测的
- **自动发现**：从来源仓库同步 + GitHub repo search 探索，新节点自动加入待验证
- **内容校验**：每轮拉取真实 GitHub 文件并比对返回内容，只返回 HTTP 200 的落地页、软 404 一律判不合格
- **自动清理**：内容校验连续不通过的站点快速退役，网络类失败需连续失败多轮才归档
- **自动排序**：按平均延迟排序，接入项目直接选最快的
- **飞书推送**：节点状态变化时推送通知（需配置 webhook）
- **语言无关**：纯 JSON 配置，Kotlin/Python/Shell 等任意语言可接入

## 在线节点排行（按延迟）

| # | 延迟 | 名称 | 带宽 | 地址 | 分类 |
|---|------|------|------|------|
| 1 | 53ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 2 | 59ms | V6 | 3.25 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 3 | 65ms | Hk | 2.76 MB/s | `https://hk.gh-proxy.org` | 通用代理 |
| 4 | 67ms | Axisnow | 2.85 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 5 | 78ms | V4 | 2.83 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 6 | 81ms | Cdn | 2.9 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 7 | 108ms | Edgeone | 2.79 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 8 | 108ms | Gp | 2.28 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 9 | 112ms | Github | 1.98 MB/s | `https://github.880824.xyz` | 通用代理 |
| 10 | 113ms | Edgeone | 1.97 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 11 | 116ms | Cdn | 1.72 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 12 | 117ms | Git | 1.77 MB/s | `https://git.820828.xyz` | 通用代理 |
| 13 | 117ms | Github | 1.95 MB/s | `https://github.boringhex.top` | 通用代理 |
| 14 | 119ms | Gh | 2.55 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 15 | 124ms | Hub | 2.57 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 16 | 124ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 17 | 126ms | Ghproxy | 1.22 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 18 | 127ms | Gh-proxy | 2.22 MB/s | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 19 | 127ms | Github | 2.28 MB/s | `https://github.ihnic.com` | 通用代理 |
| 20 | 133ms | Github | 2.06 MB/s | `https://github.788787.xyz` | 通用代理 |
| 21 | 133ms | V6 | 0.95 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 22 | 135ms | Gh | 1.67 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 23 | 136ms | Proxy | 2.87 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 24 | 137ms | Git | 2.34 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 25 | 139ms | Gh | 1.3 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 26 | 143ms | Ghp | 2.05 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 27 | 146ms | Github | 1.65 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 28 | 149ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 29 | 158ms | Gh | 2.4 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 30 | 159ms | Tvv | 1.54 MB/s | `https://tvv.tw` | 通用代理 |
| 31 | 162ms | Github | 1.91 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 32 | 162ms | Hk | 1.6 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 33 | 170ms | GH Monlor | 1.76 MB/s | `https://gh.monlor.com` | 通用代理 |
| 34 | 170ms | Gh | 2.42 MB/s | `https://gh.linkseek.net.cn` | 通用代理 |
| 35 | 175ms | Ggg | 2.0 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 36 | 177ms | Github | 1.68 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 37 | 181ms | GH-Proxy | 1.66 MB/s | `https://gh-proxy.com` | 通用代理 |
| 38 | 181ms | GH-Proxy Org | 1.51 MB/s | `https://gh-proxy.org` | 通用代理 |
| 39 | 182ms | CrashMC CDN | 1.28 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 40 | 182ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 41 | 190ms | Sina | 0.7 MB/s | `https://sina.dev` | 通用代理 |
| 42 | 196ms | Gh | 0.73 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 43 | 210ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 44 | 212ms | Fastfile | 1.47 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 45 | 212ms | Github | 1.66 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 46 | 216ms | FastGit CC | 1.15 MB/s | `https://fastgit.cc` | 通用代理 |
| 47 | 221ms | Getgit | 2.16 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 48 | 248ms | Github | 0.63 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 49 | 280ms | Ghproxy | 0.07 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 50 | 291ms | Ghproxy | 0.53 MB/s | `https://ghproxy.vip` | 通用代理 |
| 51 | 300ms | YYLX Git | 0.74 MB/s | `https://git.yylx.win` | 通用代理 |
| 52 | 334ms | Ghproxy | 0.87 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 53 | 350ms | Github-proxy | 2.17 MB/s | `https://github-proxy.memory-echoes.cn` | 通用代理 |
| 54 | 390ms | Proxy | 1.23 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 55 | 414ms | Hub | - | `https://hub.glowp.xyz` | 通用代理 |
| 56 | 428ms | GHProxy Net | - | `https://ghproxy.net` | 通用代理 |
| 57 | 481ms | Gh | 0.55 MB/s | `https://gh.39.al` | 通用代理 |
| 58 | 505ms | Gh | 0.82 MB/s | `https://gh.dpik.top` | 通用代理 |
| 59 | 544ms | Github | 0.19 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 60 | 548ms | Gh | 1.26 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 61 | 618ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 62 | 661ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 63 | 720ms | Ednovas Mirror | 0.2 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 64 | 797ms | Gh | 0.77 MB/s | `https://gh.noki.icu` | 通用代理 |
| 65 | 803ms | Ghproxy | 0.25 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 66 | 830ms | G | 0.17 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 67 | 892ms | Gh | 0.73 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 68 | 919ms | Gh | 0.17 MB/s | `https://gh.qninq.cn` | 通用代理 |
| 69 | 1025ms | Git | 0.11 MB/s | `https://git.669966.xyz` | 通用代理 |
| 70 | 1310ms | Wget | 0.02 MB/s | `https://wget.la` | 通用代理 |
| 71 | 1420ms | Gitproxy | 0.2 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 72 | 2749ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 73 | 3466ms | GHProxy MonkeyRay | 0.07 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 74 | 4760ms | GH Nxnow | 0.01 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 75 | 6259ms | Proxy | 0.03 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（14 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Gh (`gh-chjina-com`) | 26 次 |
| Ghm (`ghm-078465-xyz`) | 22 次 |
| Ghproxy (`ghproxy-sakuramoe-dev`) | 21 次 |
| Github (`github-dpik-top`) | 21 次 |
| GHFast (`ghfast-top`) | 20 次 |
| Gh (`gh-ddlc-top`) | 20 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 20 次 |
| Cfkua (`cfkua-wokaotianshi-eu-org`) | 14 次 |
| Proxy (`proxy-vvvv-ee`) | 10 次 |
| Gh (`gh-idayer-com`) | 2 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 2 次 |
| Cors (`cors-isteed-cc`) | 2 次 |
| GHFile Geekertao (`ghfile-geekertao-top`) | 1 次 |
| Jiashu (`jiashu-1win-eu-org`) | 1 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 82 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **89** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5436 个）。

## 快速接入

### 1. 拉取配置

连 GitHub raw 都打不开的环境，先拿 `bootstrap.json`（几 KB，只放最稳的几条通用代理）：
用它里面的节点拼 `fetch_path` 去拉完整清单，全挂再退回你自己打包时内置的快照。

```
冷启动用:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/bootstrap.json
随手能用:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/active-nodes.json
按能力挑:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json
全量清单:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/nodes.json
健康状态:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/status.json
```

### 2. 选节点

```
1. 拉 active-nodes.json（任意下载场景）或 mirrors.json（要区分能力）
2. 只看 verified 为真的条目，按 latency_ms 升序取候选
3. 需要特定形态（release / raw / clone / api）先按 capabilities 过滤
4. 依次尝试，失败切换到下一个；全挂回退直连 GitHub
```

### 3. 拼接 URL

```
# 通用代理（release/archive/blob/raw）
https://gh-proxy.com/https://github.com/owner/repo/releases/download/v1.0/file.zip

# CDN Raw（仅小文件，不支持 release）
https://cdn.jsdelivr.net/gh/owner/repo@main/file.json

# Git Clone
git clone https://gitclone.com/github.com/owner/repo.git
```

`mirrors.json` 的 `contract` 是通用模板，但**不是每个节点都适用**。每个节点自带 `url_template`，
优先按它拼；只有没带 `url_template` 的节点才套 `contract` 的默认模板。几条硬规则：

- 模板自己写了 `https://`（如 jsDelivr 的 `https://{node_url}/gh/{owner}/{repo}@{ref}/{path}`）时，
  `{node_url}` 只填域名；没写协议的填完整 url（含 `https://`）
- 占位符不一样：节点模板用 `{node_url}` / `{github_url}` / `{owner}` / `{repo}` / `{ref}` / `{path}`，
  `contract` 通用模板用 `{node}`
- 只做 raw 的节点（cdn_raw 类）不能拿来拼 release，`capabilities` 里没有 `release` 就直接跳过

### 4. 字段说明

- `schema_version`：数据契约版本，结构有不兼容改动才升，接入方可以据此判断要不要重新适配
- `capabilities`：raw / release / clone / api 的实测结果，按需要的形态过滤，没测到的不在列表里
- `url_template` / `url_template_policy`：见上一步，决定这个节点怎么拼
- `attribution_required` / `attribution_text` / `attribution_url`：必现字段，接入方要在设置或关于页显示这段文字
- `verified_at` / `fail_reason`（status.json）：最近一次通过校验的时间，失败时记录原因
- 节点体检字段（`active-nodes.json` / `mirrors.json` 节点）：`last_verified_at`、`verification_evidence`、`success_rate`、`checks_total`、`failure_reasons`，从启用统计的巡检轮次开始累计，详见 `docs/node-format.md`

详细接入规范见 [docs/integration.md](docs/integration.md)。

## 接入示例

| 语言 | 文件 | 说明 |
|------|------|------|
| Kotlin | [examples/kotlin/MirrorHub.kt](examples/kotlin/MirrorHub.kt) | Android 项目直接复制使用 |
| Python | [examples/python/mirrorhub.py](examples/python/mirrorhub.py) | 单文件，import 即用 |
| Shell | [examples/shell/mirrorhub.sh](examples/shell/mirrorhub.sh) | source 后调用函数 |

## 接入项目

这里登记使用 MirrorHub 数据的外部项目，目前还没有登记在册的。接入方在设置或关于页
显示 `attribution_text` 即可，欢迎提 PR 补一行。

## 客户端

`client/` 下是 Android 客户端（Jetpack Compose，minSdk 26）和 Kotlin/JVM 命令行工具。客户端支持 GitHub 链接解析、仓库与作者搜索、节点测速、多连接分块下载、断点续传、SHA-256 核对与下载凭证，以及节点清单 Ed25519 验签和后台节点刷新。App 构建 APK、CLI 构建 jar 的方式和当前限制见 [client/README.md](client/README.md)。

## 自动维护机制

```
定时跑（GitHub Actions；schedule 在平台高峰期会延迟甚至丢弃触发，实际间隔看 status.json 的 checked_at）:
  1. 同步节点 ← 从来源仓库拉取 + Code Search 发现新域名
  2. 测速所有节点（含待验证的）← 并发测 raw+release，比对返回内容；校验通过的再补测 clone / api
  3. 更新状态:
     - 新节点测速成功 → 自动加入 nodes.json
     - 连续失败 → 标记 unstable，接入项目自动过滤
     - 内容校验连错两轮 → 直接退役进 graveyard（落地页伪装不必等网络超时）
     - 网络类连续失败多轮 → 移入 graveyard
     - 不稳定节点测速成功 → 恢复 online
  4. 自动重新生成本 README（节点排行实时更新）、active-nodes、mirrors、bootstrap
  5. 按平均延迟排序
  6. 状态变化 → 飞书推送
  7. 提交所有更新回仓库
```

节点状态流转和字段说明见 [docs/node-format.md](docs/node-format.md)。

数据文件读写位于 `data/github/`，根目录同名 JSON 是 v1 兼容副本，供旧客户端和 Pages 继续读取。目录约定见 [docs/repo-layout.md](docs/repo-layout.md)。

## 提交新节点

发现了新的 GitHub 加速节点？欢迎提交！

1. 提 Issue：标题 `[新节点] https://xxx.com`，描述节点支持的功能
2. 或直接提 PR：在 `data/github/nodes.json` 对应分类中添加节点，字段格式见 [docs/node-format.md](docs/node-format.md)

新节点会先进入 `pending.json`，经过一次自动测速成功后自动加入正式列表。

## 数据来源

- 初始节点导入自 [AClon314/mirror-cn](https://github.com/AClon314/mirror-cn)（MIT），已清理失效节点
- 持续自动同步来源仓库，见 [data/github/sources.json](data/github/sources.json)
- 公益节点由社区维护，可能随时失效，请务必实现失败自动切换

## 许可证

MIT
