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

> 📊 数据自动更新于 **2026-12-20T03:47:40Z**，定时刷新。当前 ✅ **76** 通过校验 / ⚠️ **13** 不稳定 / ⚰️ **5415** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **90 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 2 | 71ms | Hk | 2.08 MB/s | `https://hk.gh-proxy.org` | 通用代理 |
| 3 | 72ms | V6 | 2.81 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 4 | 76ms | Axisnow | 2.63 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 5 | 85ms | Edgeone | 2.57 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 6 | 92ms | Cdn | 2.42 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 7 | 100ms | V4 | 2.29 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 8 | 113ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 9 | 120ms | Gp | 1.3 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 10 | 125ms | Git | 2.3 MB/s | `https://git.820828.xyz` | 通用代理 |
| 11 | 126ms | Edgeone | 1.52 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 12 | 132ms | Github | 2.81 MB/s | `https://github.880824.xyz` | 通用代理 |
| 13 | 132ms | Github | 1.99 MB/s | `https://github.boringhex.top` | 通用代理 |
| 14 | 138ms | Git | 2.51 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 15 | 138ms | Github | 3.11 MB/s | `https://github.ihnic.com` | 通用代理 |
| 16 | 141ms | Cdn | 1.38 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 17 | 141ms | Ghp | 2.74 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 18 | 143ms | Hub | 2.84 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 19 | 144ms | Gh | 2.92 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 20 | 149ms | Gh | 2.37 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 21 | 149ms | V6 | 1.6 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 22 | 151ms | Proxy | 2.19 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 23 | 152ms | Hk | 1.3 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 24 | 154ms | Ghproxy | 2.42 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 25 | 156ms | Gh | 2.46 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 26 | 157ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 27 | 160ms | Github | 2.6 MB/s | `https://github.788787.xyz` | 通用代理 |
| 28 | 161ms | Gh-proxy | 2.51 MB/s | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 29 | 171ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 30 | 175ms | Getgit | 3.39 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 31 | 176ms | Jiashu | 2.52 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 32 | 179ms | GH-Proxy | 1.51 MB/s | `https://gh-proxy.com` | 通用代理 |
| 33 | 179ms | GH-Proxy Org | 1.49 MB/s | `https://gh-proxy.org` | 通用代理 |
| 34 | 180ms | GH Monlor | 1.69 MB/s | `https://gh.monlor.com` | 通用代理 |
| 35 | 183ms | Github | 3.01 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 36 | 188ms | Ggg | 2.85 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 37 | 193ms | Tvv | 1.88 MB/s | `https://tvv.tw` | 通用代理 |
| 38 | 195ms | Github | 2.88 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 39 | 196ms | Gitproxy | 2.75 MB/s | `https://gitproxy.mrhjx.cn` | 通用代理 |
| 40 | 197ms | Gh | 2.96 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 41 | 199ms | Gh | 0.6 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 42 | 201ms | Gh | 2.48 MB/s | `https://gh.idayer.com` | 通用代理 |
| 43 | 202ms | CrashMC CDN | 1.96 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 44 | 208ms | FastGit CC | 1.27 MB/s | `https://fastgit.cc` | 通用代理 |
| 45 | 209ms | Github | 2.19 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 46 | 222ms | Gh | 2.68 MB/s | `https://gh.linkseek.net.cn` | 通用代理 |
| 47 | 230ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 48 | 232ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 49 | 233ms | Github | 2.86 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 50 | 240ms | Github | 0.35 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 51 | 245ms | Ghproxy | 0.66 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 52 | 249ms | Sina | 0.83 MB/s | `https://sina.dev` | 通用代理 |
| 53 | 288ms | Fastfile | 1.58 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 54 | 294ms | Ghproxy | 1.04 MB/s | `https://ghproxy.vip` | 通用代理 |
| 55 | 307ms | Ghproxy | 0.73 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 56 | 340ms | Github-proxy | 2.54 MB/s | `https://github-proxy.memory-echoes.cn` | 通用代理 |
| 57 | 344ms | Cors | 1.5 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 58 | 374ms | Proxy | 1.58 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 59 | 393ms | Hub | 0.33 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 60 | 406ms | YYLX Git | 1.38 MB/s | `https://git.yylx.win` | 通用代理 |
| 61 | 411ms | GHProxy Net | 0.03 MB/s | `https://ghproxy.net` | 通用代理 |
| 62 | 518ms | Gh | 0.93 MB/s | `https://gh.39.al` | 通用代理 |
| 63 | 530ms | Gh | 1.59 MB/s | `https://gh.dpik.top` | 通用代理 |
| 64 | 559ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 65 | 590ms | Gh | 0.97 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 66 | 611ms | GHFile Geekertao | 0.72 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 67 | 670ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 68 | 700ms | Github | 0.48 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 69 | 936ms | Ghproxy | 0.25 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 70 | 963ms | Gitproxy | 0.14 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 71 | 973ms | G | 0.18 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 72 | 1026ms | GH Nxnow | 0.1 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 73 | 1028ms | Git | 0.14 MB/s | `https://git.669966.xyz` | 通用代理 |
| 74 | 1366ms | Wget | - | `https://wget.la` | 通用代理 |
| 75 | 2505ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 76 | 3320ms | GHProxy MonkeyRay | 0.1 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 77 | 6605ms | Proxy | 0.02 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（13 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Ghproxy (`ghproxy-it`) | 27 次 |
| Gh (`gh-chjina-com`) | 19 次 |
| Ghm (`ghm-078465-xyz`) | 15 次 |
| Ghproxy (`ghproxy-sakuramoe-dev`) | 14 次 |
| Github (`github-dpik-top`) | 14 次 |
| GHFast (`ghfast-top`) | 13 次 |
| Gh (`gh-ddlc-top`) | 13 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 13 次 |
| Cfkua (`cfkua-wokaotianshi-eu-org`) | 7 次 |
| Gh (`gh-noki-icu`) | 6 次 |
| Gh (`gh-noki-eu-org`) | 6 次 |
| Proxy (`proxy-vvvv-ee`) | 3 次 |
| Ednovas Mirror (`github-ednovas-xyz`) | 1 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 83 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **90** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5415 个）。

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
