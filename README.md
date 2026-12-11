# MirrorHub

GitHub 加速节点维护仓库：自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址、浏览节点看板、按仓库拉近期产物）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-11T09:01:01Z**，定时刷新。当前 ✅ **80** 通过校验 / ⚠️ **142** 不稳定 / ⚰️ **5175** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **223 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 63ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 2 | 77ms | V6 | 3.69 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 3 | 84ms | Cdn | 3.44 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 4 | 87ms | Axisnow | 3.09 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 5 | 88ms | V4 | 2.95 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 6 | 93ms | Edgeone | 2.61 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 7 | 114ms | Cdn | 1.89 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 8 | 119ms | Ghp | 3.36 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 9 | 123ms | Edgeone | 2.37 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 10 | 131ms | Github | 3.39 MB/s | `https://github.788787.xyz` | 通用代理 |
| 11 | 132ms | Gp | 4.03 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 12 | 133ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 13 | 138ms | Gh | 3.55 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 14 | 138ms | Github | 3.24 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 15 | 139ms | Gh | 3.18 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 16 | 140ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 17 | 144ms | Jiashu | 3.88 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 18 | 145ms | Gh | 3.06 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 19 | 145ms | Github | 4.01 MB/s | `https://github.880824.xyz` | 通用代理 |
| 20 | 145ms | Hub | 3.38 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 21 | 146ms | Git | 3.29 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 22 | 147ms | Gh | 3.43 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 23 | 150ms | Git | 3.44 MB/s | `https://git.820828.xyz` | 通用代理 |
| 24 | 150ms | Hk | 1.58 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 25 | 154ms | Proxy | 3.5 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 26 | 159ms | Github | 2.33 MB/s | `https://github.ihnic.com` | 通用代理 |
| 27 | 161ms | Ggg | 3.5 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 28 | 162ms | Github | 3.46 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 29 | 165ms | V6 | 2.41 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 30 | 170ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 31 | 171ms | Github | 2.83 MB/s | `https://github.boringhex.top` | 通用代理 |
| 32 | 172ms | GH Monlor | 1.16 MB/s | `https://gh.monlor.com` | 通用代理 |
| 33 | 174ms | Github | 3.85 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 34 | 174ms | Github | 4.37 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 35 | 184ms | Gh | 0.57 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 36 | 184ms | Gh | 2.17 MB/s | `https://gh.chjina.com` | 通用代理 |
| 37 | 186ms | Gh-proxy | 3.29 MB/s | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 38 | 188ms | GH-Proxy | 1.79 MB/s | `https://gh-proxy.com` | 通用代理 |
| 39 | 190ms | FastGit CC | 1.5 MB/s | `https://fastgit.cc` | 通用代理 |
| 40 | 192ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 41 | 196ms | Ghproxy | 2.88 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 42 | 197ms | Gh | 1.7 MB/s | `https://gh.idayer.com` | 通用代理 |
| 43 | 202ms | Fastfile | 2.18 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 44 | 206ms | Sina | 0.98 MB/s | `https://sina.dev` | 通用代理 |
| 45 | 206ms | Tvv | 2.44 MB/s | `https://tvv.tw` | 通用代理 |
| 46 | 217ms | CrashMC CDN | 1.76 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 47 | 218ms | Github | 2.97 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 48 | 219ms | GH-Proxy Org | 1.78 MB/s | `https://gh-proxy.org` | 通用代理 |
| 49 | 223ms | Ghproxy | 1.23 MB/s | `https://ghproxy.vip` | 通用代理 |
| 50 | 227ms | Proxy | 1.74 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 51 | 236ms | Ghproxy | 0.76 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 52 | 237ms | Getgit | 3.08 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 53 | 247ms | Ghproxy | 0.82 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 54 | 263ms | Ghm | 1.27 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 55 | 267ms | Gh | 3.51 MB/s | `https://gh.linkseek.net.cn` | 通用代理 |
| 56 | 293ms | GHFast | 0.63 MB/s | `https://ghfast.top` | 通用代理 |
| 57 | 320ms | Cfkua | 2.33 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 58 | 324ms | Gh | 0.81 MB/s | `https://gh.noki.icu` | 通用代理 |
| 59 | 353ms | YYLX Git | 0.49 MB/s | `https://git.yylx.win` | 通用代理 |
| 60 | 355ms | Gh | 0.8 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 61 | 357ms | Ghproxy | 0.7 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 62 | 357ms | Github | 0.25 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 63 | 416ms | Gh | 1.06 MB/s | `https://gh.39.al` | 通用代理 |
| 64 | 454ms | Hub | 0.36 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 65 | 462ms | Ednovas Mirror | 0.41 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 66 | 466ms | GHProxy Net | 0.02 MB/s | `https://ghproxy.net` | 通用代理 |
| 67 | 540ms | Github | 0.23 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 68 | 606ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 69 | 619ms | Gh | 1.21 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 70 | 629ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 71 | 716ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 72 | 761ms | Ghproxy | 0.26 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 73 | 806ms | Gh | 1.64 MB/s | `https://gh.dpik.top` | 通用代理 |
| 74 | 844ms | GHFile Geekertao | 2.18 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 75 | 934ms | Gitproxy | 0.17 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 76 | 962ms | G | 0.24 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 77 | 1332ms | Wget | 0.02 MB/s | `https://wget.la` | 通用代理 |
| 78 | 2574ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 79 | 2902ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 80 | 3507ms | GHProxy MonkeyRay | 0.05 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 81 | 6021ms | Proxy | 0.03 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（142 个，列失败最多的 20 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Eudic (`eudic-net`) | 27 次 |
| Quantnet (`quantnet-com`) | 27 次 |
| Yunzhiai (`yunzhiai-cn`) | 26 次 |
| Yourdomain (`yourdomain-com`) | 25 次 |
| Atomgit (`atomgit-com`) | 25 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 25 次 |
| Mimo (`mimo-mi-com`) | 25 次 |
| Terranor (`terranor-no`) | 25 次 |
| Manual (`manual-getsurfboard-com`) | 25 次 |
| Gitcode (`gitcode-com`) | 25 次 |
| Ccgather (`ccgather-com`) | 25 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 25 次 |
| Demo (`demo-whodb-com`) | 25 次 |
| Hevolve (`hevolve-ai`) | 25 次 |
| Internhack (`internhack-xyz`) | 25 次 |
| Local-mcp (`local-mcp-com`) | 25 次 |
| Memstack (`memstack-pro`) | 25 次 |
| Os (`os-ryo-lu`) | 25 次 |
| Sprite (`sprite-gorest-ai`) | 25 次 |
| Caiji (`caiji-cyou`) | 25 次 |

其余 122 个从略，完整列表见 [status.json](status.json)。

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 216 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **223** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5175 个）。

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

## 提交新节点

发现了新的 GitHub 加速节点？欢迎提交！

1. 提 Issue：标题 `[新节点] https://xxx.com`，描述节点支持的功能
2. 或直接提 PR：在 `nodes.json` 对应分类中添加节点，字段格式见 [docs/node-format.md](docs/node-format.md)

新节点会先进入 `pending.json`，经过一次自动测速成功后自动加入正式列表。

## 数据来源

- 初始节点导入自 [AClon314/mirror-cn](https://github.com/AClon314/mirror-cn)（MIT），已清理失效节点
- 持续自动同步来源仓库，见 [sources.json](sources.json)
- 公益节点由社区维护，可能随时失效，请务必实现失败自动切换

## 许可证

MIT
