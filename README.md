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

> 📊 数据自动更新于 **2026-12-27T04:29:56Z**，定时刷新。当前公开榜单 ✅ **52** 个节点通过校验 / ⚠️ **1** 不稳定 / ⚰️ **5454** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **53 个白名单候选节点**，4 大分类；只有通过内容校验的节点进入公开榜单
- **能力矩阵**：[mirrors.json](mirrors.json) 逐个标出节点支持 raw / release / clone / api 里哪几类，都是巡检实测的
- **自动发现**：从来源仓库同步 + GitHub repo search 探索，新节点自动加入待验证
- **内容校验**：每轮拉取真实 GitHub 文件并比对返回内容，只返回 HTTP 200 的落地页、软 404 一律判不合格
- **自动清理**：内容校验连续不通过的站点快速退役，网络类失败需连续失败多轮才归档
- **自动排序**：分段校验通过优先、再按平均延迟排序，接入项目直接选最快的
- **分段校验**：固定文件发 512KB Range 请求，核对 Content-Range 区间与总长，伪 Range 节点不进入快速清单
- **飞书推送**：节点状态变化时推送通知（需配置 webhook）
- **语言无关**：纯 JSON 配置，Kotlin/Python/Shell 等任意语言可接入

## 在线节点排行（分段校验通过优先）

> 仅展示白名单域名内、通过内容校验的节点；仅做网页浏览、未做内容校验的网页镜像不进入榜单。

| # | 延迟 | 名称 | 带宽 | 分段 | 地址 | 分类 |
|---|------|------|------|------|------|------|
| 1 | 61ms | jsDelivr CDN | - | 支持 | `cdn.jsdelivr.net` | CDN Raw |
| 2 | 124ms | Gh-proxy | 2.88 MB/s | 支持 | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 3 | 176ms | jsDelivr Fastly | - | 支持 | `fastly.jsdelivr.net` | CDN Raw |
| 4 | 181ms | Sina | - | 支持 | `https://sina.dev` | 通用代理 |
| 5 | 230ms | jsDelivr OriginFastly | - | 支持 | `originfastly.jsdelivr.net` | CDN Raw |
| 6 | 247ms | CrashMC CDN | 0.63 MB/s | 支持 | `https://cdn.crashmc.com` | 通用代理 |
| 7 | 289ms | Ghproxy | 0.48 MB/s | 支持 | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 8 | 297ms | Github | 1.15 MB/s | 支持 | `https://github.cnxiaobai.com` | 通用代理 |
| 9 | 514ms | Gh | 0.39 MB/s | 支持 | `https://gh.dpik.top` | 通用代理 |
| 10 | 515ms | Gh | 0.68 MB/s | 支持 | `https://gh.sixyin.com` | 通用代理 |
| 11 | 525ms | GHProxy Net | 0.25 MB/s | 支持 | `https://ghproxy.net` | 通用代理 |
| 12 | 570ms | Ghproxy | 0.18 MB/s | 支持 | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 13 | 576ms | Gh | - | 支持 | `https://gh.noki.icu` | 通用代理 |
| 14 | 588ms | Gitproxy | 0.32 MB/s | 支持 | `https://gitproxy.127731.xyz` | 通用代理 |
| 15 | 661ms | Ghproxy | 0.44 MB/s | 支持 | `https://ghproxy.053000.xyz` | 通用代理 |
| 16 | 766ms | Git | 0.51 MB/s | 支持 | `https://git.669966.xyz` | 通用代理 |
| 17 | 774ms | G | 0.28 MB/s | 支持 | `https://g.blfrp.cn` | 通用代理 |
| 18 | 848ms | Gh | 0.24 MB/s | 支持 | `https://gh.qninq.cn` | 通用代理 |
| 19 | 2820ms | GHProxy MonkeyRay | 0.08 MB/s | 支持 | `https://ghproxy.monkeyray.net` | 通用代理 |
| 20 | 45ms | Hk | 4.9 MB/s | 异常 | `https://hk.gh-proxy.org` | 通用代理 |
| 21 | 52ms | V6 | 5.65 MB/s | 异常 | `https://v6.gh-proxy.org` | 通用代理 |
| 22 | 60ms | Edgeone | 3.33 MB/s | 异常 | `https://edgeone.gh-proxy.org` | 通用代理 |
| 23 | 60ms | Axisnow | 4.53 MB/s | 异常 | `https://axisnow.gh-proxy.org` | 通用代理 |
| 24 | 63ms | Cdn | 4.39 MB/s | 异常 | `https://cdn.gh-proxy.org` | 通用代理 |
| 25 | 64ms | V4 | 2.7 MB/s | 异常 | `https://v4.gh-proxy.org` | 通用代理 |
| 26 | 98ms | Cdn | 2.67 MB/s | 异常 | `https://cdn.gh-proxy.com` | 通用代理 |
| 27 | 98ms | Edgeone | 2.39 MB/s | 异常 | `https://edgeone.gh-proxy.com` | 通用代理 |
| 28 | 99ms | Gp | 3.08 MB/s | 异常 | `https://gp.871201.xyz` | 通用代理 |
| 29 | 101ms | Git | 3.61 MB/s | 异常 | `https://git.820828.xyz` | 通用代理 |
| 30 | 102ms | Gh | 3.48 MB/s | 异常 | `https://gh.404cafe.fun` | 通用代理 |
| 31 | 103ms | Github | 3.41 MB/s | 异常 | `https://github.880824.xyz` | 通用代理 |
| 32 | 104ms | Proxy | 3.36 MB/s | 异常 | `https://proxy.baguoyuyan.com` | 通用代理 |
| 33 | 105ms | Github | 1.65 MB/s | 异常 | `https://github.788787.xyz` | 通用代理 |
| 34 | 109ms | jsDelivr GCore | - | 异常 | `gcore.jsdelivr.net` | CDN Raw |
| 35 | 109ms | Github | 3.43 MB/s | 异常 | `https://github.ihnic.com` | 通用代理 |
| 36 | 110ms | Gh | 3.4 MB/s | 异常 | `https://gh.996986.xyz` | 通用代理 |
| 37 | 110ms | Git | 3.45 MB/s | 异常 | `https://git.951959483.xyz` | 通用代理 |
| 38 | 114ms | Hub | 3.83 MB/s | 异常 | `https://hub.ddayh.com` | 通用代理 |
| 39 | 116ms | Github | 3.22 MB/s | 异常 | `https://github.boringhex.top` | 通用代理 |
| 40 | 123ms | jsDelivr TestingCF | - | 异常 | `testingcf.jsdelivr.net` | CDN Raw |
| 41 | 124ms | Gh | 3.24 MB/s | 异常 | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 42 | 126ms | Hk | 2.38 MB/s | 异常 | `https://hk.gh-proxy.com` | 通用代理 |
| 43 | 128ms | Gh | 3.18 MB/s | 异常 | `https://gh.198962.xyz` | 通用代理 |
| 44 | 131ms | V6 | 1.34 MB/s | 异常 | `https://v6.gh-proxy.com` | 通用代理 |
| 45 | 162ms | GH-Proxy | 2.64 MB/s | 异常 | `https://gh-proxy.com` | 通用代理 |
| 46 | 163ms | GH-Proxy Org | 3.49 MB/s | 异常 | `https://gh-proxy.org` | 通用代理 |
| 47 | 182ms | Github | 3.65 MB/s | 异常 | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 48 | 190ms | Gh | 3.32 MB/s | 异常 | `https://gh.idayer.com` | 通用代理 |
| 49 | 202ms | Github | 3.75 MB/s | 异常 | `https://github.mlmle.cn` | 通用代理 |
| 50 | 246ms | Github | 3.07 MB/s | 异常 | `https://github.1ms.xx.kg` | 通用代理 |
| 51 | 434ms | Hub | 0.3 MB/s | 异常 | `https://hub.glowp.xyz` | 通用代理 |
| 52 | 876ms | Gh | 0.34 MB/s | 异常 | `https://gh.noki.eu.org` | 通用代理 |


### ⚠️ 不稳定节点（1 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Github (`github-dpik-top`) | 21 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 48 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 0 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 0 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **53** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5454 个）。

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
2. 只看 verified 为真的条目；需要分段下载时要求 range_ok 为真，或至少避开 range_ok 为假的节点
3. 需要特定形态（release / raw / clone / api）先按 capabilities 过滤，镜像与直连同场竞速
4. 依次尝试，失败切换到下一个；都不优于直连时直接走直连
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

## 提交新节点与反馈

发现了新的 GitHub 加速节点，或者使用中遇到问题，可以在客户端里填写提交：

- 打开 MirrorHub「设置 → 反馈与提交」，选择「问题反馈」或「新节点」，首页底部也有快捷入口。
- 免登录提交通过独立中继服务把内容转成仓库 Issue，入口配置在服务端 `feedback.json`，客户端从中性服务成对拉取配置与 `feedback.sig` 并用内置公钥验签，部署方法见 [docs/feedback-relay.md](docs/feedback-relay.md)。未配置中继或连不上时，应用会保留表单内容，支持复制或调用系统分享。中继地址与签名由健康检查工作流发布，无需重新安装应用即可生效。
- 反馈会由中继创建为项目 Issue；公开仓库中标题、正文、节点地址和可选联系方式对所有人可见，请勿填写密码、token、身份证等敏感信息。
- 也可以手动提 Issue（模板已提供）或直接提 PR：在 `data/github/nodes.json` 对应分类中添加节点，字段格式见 [docs/node-format.md](docs/node-format.md)。

新节点会先进入 `pending.json`，经过一次自动测速成功后自动加入正式列表。

## 数据来源

- 初始节点导入自 [AClon314/mirror-cn](https://github.com/AClon314/mirror-cn)（MIT），已清理失效节点
- 持续自动同步来源仓库，见 [data/github/sources.json](data/github/sources.json)
- 公益节点由社区维护，可能随时失效，请务必实现失败自动切换

## 许可证

MIT
