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

> 📊 数据自动更新于 **2026-12-20T16:52:59Z**，定时刷新。当前 ✅ **72** 通过校验 / ⚠️ **16** 不稳定 / ⚰️ **5418** 已失效归档。页面会提示数据是否已经陈旧。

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
| 1 | 52ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 2 | 68ms | V6 | 4.17 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 3 | 73ms | Hk | 3.6 MB/s | `https://hk.gh-proxy.org` | 通用代理 |
| 4 | 74ms | Axisnow | 2.67 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 5 | 85ms | Edgeone | 3.03 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 6 | 89ms | Cdn | 2.58 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 7 | 95ms | V4 | 2.07 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 8 | 118ms | Gp | 2.58 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 9 | 120ms | Edgeone | 1.24 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 10 | 123ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 11 | 124ms | Github | 2.43 MB/s | `https://github.boringhex.top` | 通用代理 |
| 12 | 125ms | Git | 2.75 MB/s | `https://git.820828.xyz` | 通用代理 |
| 13 | 125ms | Github | 2.76 MB/s | `https://github.880824.xyz` | 通用代理 |
| 14 | 130ms | Gh | 2.58 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 15 | 135ms | Cdn | 1.33 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 16 | 135ms | Github | 2.8 MB/s | `https://github.ihnic.com` | 通用代理 |
| 17 | 138ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 18 | 138ms | Hub | 3.34 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 19 | 140ms | Git | 2.92 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 20 | 141ms | Ghproxy | 2.74 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 21 | 142ms | Proxy | 2.82 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 22 | 144ms | Gh | 3.18 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 23 | 150ms | Github | 3.07 MB/s | `https://github.788787.xyz` | 通用代理 |
| 24 | 152ms | Gh | 2.64 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 25 | 154ms | Gh-proxy | 2.79 MB/s | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 26 | 158ms | Hk | 1.47 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 27 | 159ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 28 | 164ms | Tvv | 2.1 MB/s | `https://tvv.tw` | 通用代理 |
| 29 | 165ms | V6 | 2.38 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 30 | 168ms | GH Monlor | 2.69 MB/s | `https://gh.monlor.com` | 通用代理 |
| 31 | 168ms | Getgit | 2.75 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 32 | 169ms | Github | 2.7 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 33 | 171ms | GH-Proxy Org | 1.07 MB/s | `https://gh-proxy.org` | 通用代理 |
| 34 | 172ms | Ggg | 2.09 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 35 | 173ms | GH-Proxy | 2.18 MB/s | `https://gh-proxy.com` | 通用代理 |
| 36 | 174ms | Gh | 2.97 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 37 | 178ms | Github | 2.5 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 38 | 182ms | Gh | 2.88 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 39 | 183ms | Github | 2.24 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 40 | 193ms | CrashMC CDN | 2.16 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 41 | 198ms | FastGit CC | 1.55 MB/s | `https://fastgit.cc` | 通用代理 |
| 42 | 203ms | Gh | 2.82 MB/s | `https://gh.linkseek.net.cn` | 通用代理 |
| 43 | 208ms | Github | 2.8 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 44 | 221ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 45 | 227ms | Sina | 3.4 MB/s | `https://sina.dev` | 通用代理 |
| 46 | 228ms | Github | 1.65 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 47 | 229ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 48 | 245ms | Fastfile | 1.53 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 49 | 246ms | Ghproxy | 0.08 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 50 | 256ms | Ghproxy | 1.88 MB/s | `https://ghproxy.vip` | 通用代理 |
| 51 | 333ms | Ghproxy | 0.46 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 52 | 343ms | YYLX Git | 3.31 MB/s | `https://git.yylx.win` | 通用代理 |
| 53 | 368ms | Github-proxy | 0.5 MB/s | `https://github-proxy.memory-echoes.cn` | 通用代理 |
| 54 | 403ms | Proxy | 3.57 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 55 | 410ms | Hub | - | `https://hub.glowp.xyz` | 通用代理 |
| 56 | 440ms | GHProxy Net | 0.03 MB/s | `https://ghproxy.net` | 通用代理 |
| 57 | 472ms | Gh | 1.16 MB/s | `https://gh.39.al` | 通用代理 |
| 58 | 570ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 59 | 592ms | Gh | 0.63 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 60 | 606ms | Gh | 0.45 MB/s | `https://gh.dpik.top` | 通用代理 |
| 61 | 628ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 62 | 634ms | Ednovas Mirror | 0.22 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 63 | 662ms | Github | 0.32 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 64 | 842ms | Gh | 0.58 MB/s | `https://gh.noki.icu` | 通用代理 |
| 65 | 883ms | Ghproxy | 0.35 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 66 | 895ms | G | 0.2 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 67 | 897ms | Gh | 0.8 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 68 | 1108ms | Gitproxy | 0.17 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 69 | 1363ms | Wget | 0.04 MB/s | `https://wget.la` | 通用代理 |
| 70 | 2544ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 71 | 3054ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 72 | 3179ms | GHProxy MonkeyRay | 0.08 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 73 | 6739ms | Proxy | 0.03 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（16 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Gh (`gh-chjina-com`) | 21 次 |
| Ghm (`ghm-078465-xyz`) | 17 次 |
| Ghproxy (`ghproxy-sakuramoe-dev`) | 16 次 |
| Github (`github-dpik-top`) | 16 次 |
| GHFast (`ghfast-top`) | 15 次 |
| Gh (`gh-ddlc-top`) | 15 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 15 次 |
| Cfkua (`cfkua-wokaotianshi-eu-org`) | 9 次 |
| Proxy (`proxy-vvvv-ee`) | 5 次 |
| GHFile Geekertao (`ghfile-geekertao-top`) | 2 次 |
| Gh (`gh-idayer-com`) | 2 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 2 次 |
| Cors (`cors-isteed-cc`) | 2 次 |
| Git (`git-669966-xyz`) | 1 次 |
| Jiashu (`jiashu-1win-eu-org`) | 1 次 |
| Ghp (`ghp-keleyaa-com`) | 1 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 82 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **89** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5418 个）。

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

`client/` 下是下载客户端的核心实现（Kotlin/JVM）：读 bootstrap、按模板拼加速链接、并发测速、换节点续传下载。
Android 界面还没接，现阶段可以直接当命令行工具用，编译方式见 `client/README.md`。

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
