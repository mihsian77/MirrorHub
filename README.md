<p align="center">
  <img src="assets/icon/icon-256.png" width="104" height="104" alt="MirrorHub">
</p>

<h1 align="center">MirrorHub</h1>

<p align="center">面向 Android 的轻量开源应用商店，同时维护经巡检校验的 GitHub 加速节点池。</p>

<p align="center">
  <a href="https://github.com/mihsian77/MirrorHub/releases">下载客户端</a> ·
  <a href="client/README.md">客户端说明</a> ·
  <a href="https://mihsian77.github.io/MirrorHub/">网页版</a> ·
  <a href="docs/integration.md">节点接入</a> ·
  <a href="mirrors.json">mirrors.json</a>
</p>

<p align="center">
  <img src="assets/screenshots/store-home.png" width="240" alt="商店首页">
  <img src="assets/screenshots/collections.png" width="240" alt="本地合集">
  <img src="assets/screenshots/app-detail.png" width="240" alt="仓库应用详情">
</p>

<p align="center"><sub>界面预览（开发环境渲染）；安装包与测试范围以 <a href="https://github.com/mihsian77/MirrorHub/releases">Releases</a> 为准。</sub></p>

MirrorHub 的 Android 客户端用于浏览 GitHub 开源项目、原生查看 README、下载并校验 Release APK、登记已安装应用和检查更新；下载与测速复用仓库维护的加速节点池。节点数据也继续以 JSON 形式提供给其他项目接入。

## 客户端

- **开源商店**：主题入口、精选仓库、最近更新、已安装/可更新区块、本地合集与收藏；合集只保存在本机，支持 JSON 导入导出。
- **仓库与 README**：原生 Compose 渲染标题、列表、表格、代码块、引用、折叠块、相对图片与 SVG，不加载 WebView，也不执行脚本；简介、README 与 Release 说明按需在线翻译。
- **APK 与更新**：本地读取 APK 包名、版本、SDK、权限、ABI 与签名证书 SHA-256；登记已安装应用，检查关联仓库的正式 Release，校验包名、versionCode 递增与签名连续性后交给系统安装器。
- **下载与文件**：支持 GitHub 链接、公开 HTTP(S) 直链、多节点加速与 Range 分片、暂停续传、失败重试、下载队列持久化、仅 Wi-Fi 下载、SHA-256 校验和系统分享入口。
- **GitHub 登录**：使用 GitHub Device Flow（一次性验证码 + 官方验证页），不需要 Client Secret 或自建回调中继；access/refresh token 由 Android Keystore 加密保存，可同步与操作公开星标。
- **隐私**：不建账号、不做统计；带 Token 的 API 请求只直连 `api.github.com`，直链只连源站；诊断摘要仅在本机生成并脱敏。详见 [client/README.md](client/README.md)。

## 下载与构建

- 正式包与测试预发布包统一放在 [Releases](https://github.com/mihsian77/MirrorHub/releases)；预发布版仅供测试，不自动推送给稳定版用户。
- 最低 Android 8.0（API 26）。0.4.1 起包名为 `com.mirrorhub.android`，与 0.4.3 保持相同 Release 签名，可直接覆盖安装。
- 源码构建、CLI 用法和客户端模块说明见 [client/README.md](client/README.md)，仓库目录见 [docs/repo-layout.md](docs/repo-layout.md)。

## 节点池数据

MirrorHub 同时维护一套自动巡检的 GitHub 加速节点池，数据继续提供给其他项目接入。

> 数据自动更新于 **2026-12-28T04:55:05Z**。当前公开榜单 ✅ **51** 个在线且通过校验 / ⚠️ **2** 不稳定 / ⚰️ **5454** 已失效归档。

- **候选规模**：白名单候选节点共 **53** 个，4 大分类；只有通过内容校验的节点进入公开榜单
- **能力矩阵**：[mirrors.json](mirrors.json) 逐个标出节点支持 raw / release / clone / api 里哪几类，都是巡检实测的
- **自动发现与校验**：从来源仓库同步 + GitHub repo search 探索；每轮拉取真实 GitHub 文件比对返回内容，只返回 HTTP 200 的落地页、软 404 一律判不合格
- **排序与清理**：分段校验通过优先、再按平均延迟排序；连续失败标记不稳定，内容持续不符或网络连续失败多轮归档
- **多种接入**：[active-nodes.json](active-nodes.json) 是按注册域精选的接入清单，[mirrors.json](mirrors.json) 提供完整能力矩阵，[bootstrap.json](bootstrap.json) 用于冷启动

<details>
<summary>展开完整在线节点排行与不稳定节点</summary>

### 在线节点排行（分段校验通过优先）

> 仅展示白名单域名内、通过内容校验的节点；仅做网页浏览、未做内容校验的网页镜像不进入榜单。

| # | 延迟 | 名称 | 带宽 | 分段 | 地址 | 分类 |
|---|------|------|------|------|------|------|
| 1 | 121ms | Gh-proxy | 2.57 MB/s | 支持 | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 2 | 167ms | Sina | 0.74 MB/s | 支持 | `https://sina.dev` | 通用代理 |
| 3 | 186ms | jsDelivr Fastly | - | 支持 | `fastly.jsdelivr.net` | CDN Raw |
| 4 | 242ms | jsDelivr OriginFastly | - | 支持 | `originfastly.jsdelivr.net` | CDN Raw |
| 5 | 264ms | Github | 0.44 MB/s | 支持 | `https://github.cnxiaobai.com` | 通用代理 |
| 6 | 315ms | Ghproxy | 0.36 MB/s | 支持 | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 7 | 498ms | Gh | 0.7 MB/s | 支持 | `https://gh.dpik.top` | 通用代理 |
| 8 | 505ms | Gh | 0.71 MB/s | 支持 | `https://gh.sixyin.com` | 通用代理 |
| 9 | 522ms | Gitproxy | 0.22 MB/s | 支持 | `https://gitproxy.127731.xyz` | 通用代理 |
| 10 | 530ms | GHProxy Net | 0.24 MB/s | 支持 | `https://ghproxy.net` | 通用代理 |
| 11 | 581ms | Gh | 0.59 MB/s | 支持 | `https://gh.noki.icu` | 通用代理 |
| 12 | 704ms | Git | 0.25 MB/s | 支持 | `https://git.669966.xyz` | 通用代理 |
| 13 | 754ms | Ghproxy | 1.86 MB/s | 支持 | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 14 | 884ms | Gh | 0.59 MB/s | 支持 | `https://gh.noki.eu.org` | 通用代理 |
| 15 | 3154ms | GHProxy MonkeyRay | 0.09 MB/s | 支持 | `https://ghproxy.monkeyray.net` | 通用代理 |
| 16 | 48ms | V6 | 2.53 MB/s | 异常 | `https://v6.gh-proxy.org` | 通用代理 |
| 17 | 50ms | Hk | 2.17 MB/s | 异常 | `https://hk.gh-proxy.org` | 通用代理 |
| 18 | 60ms | jsDelivr CDN | - | 异常 | `cdn.jsdelivr.net` | CDN Raw |
| 19 | 62ms | Edgeone | 2.37 MB/s | 异常 | `https://edgeone.gh-proxy.org` | 通用代理 |
| 20 | 64ms | Axisnow | 1.91 MB/s | 异常 | `https://axisnow.gh-proxy.org` | 通用代理 |
| 21 | 67ms | Cdn | 1.78 MB/s | 异常 | `https://cdn.gh-proxy.org` | 通用代理 |
| 22 | 80ms | V4 | 2.54 MB/s | 异常 | `https://v4.gh-proxy.org` | 通用代理 |
| 23 | 100ms | Gh | 2.55 MB/s | 异常 | `https://gh.198962.xyz` | 通用代理 |
| 24 | 101ms | Git | 2.5 MB/s | 异常 | `https://git.820828.xyz` | 通用代理 |
| 25 | 102ms | Github | 2.04 MB/s | 异常 | `https://github.880824.xyz` | 通用代理 |
| 26 | 105ms | Github | 2.22 MB/s | 异常 | `https://github.ihnic.com` | 通用代理 |
| 27 | 105ms | Gp | 2.27 MB/s | 异常 | `https://gp.871201.xyz` | 通用代理 |
| 28 | 106ms | Edgeone | 1.16 MB/s | 异常 | `https://edgeone.gh-proxy.com` | 通用代理 |
| 29 | 107ms | Gh | 1.58 MB/s | 异常 | `https://gh.996986.xyz` | 通用代理 |
| 30 | 107ms | Gh | 2.51 MB/s | 异常 | `https://gh.404cafe.fun` | 通用代理 |
| 31 | 108ms | jsDelivr GCore | - | 异常 | `gcore.jsdelivr.net` | CDN Raw |
| 32 | 108ms | Cdn | 1.31 MB/s | 异常 | `https://cdn.gh-proxy.com` | 通用代理 |
| 33 | 109ms | Proxy | 2.33 MB/s | 异常 | `https://proxy.baguoyuyan.com` | 通用代理 |
| 34 | 110ms | Git | 2.25 MB/s | 异常 | `https://git.951959483.xyz` | 通用代理 |
| 35 | 111ms | Github | 2.22 MB/s | 异常 | `https://github.788787.xyz` | 通用代理 |
| 36 | 117ms | jsDelivr TestingCF | - | 异常 | `testingcf.jsdelivr.net` | CDN Raw |
| 37 | 117ms | Hub | 2.37 MB/s | 异常 | `https://hub.ddayh.com` | 通用代理 |
| 38 | 124ms | Github | 2.44 MB/s | 异常 | `https://github.boringhex.top` | 通用代理 |
| 39 | 131ms | Gh | 1.87 MB/s | 异常 | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 40 | 132ms | V6 | 1.85 MB/s | 异常 | `https://v6.gh-proxy.com` | 通用代理 |
| 41 | 134ms | Hk | 0.98 MB/s | 异常 | `https://hk.gh-proxy.com` | 通用代理 |
| 42 | 154ms | GH-Proxy | 1.14 MB/s | 异常 | `https://gh-proxy.com` | 通用代理 |
| 43 | 154ms | GH-Proxy Org | 2.63 MB/s | 异常 | `https://gh-proxy.org` | 通用代理 |
| 44 | 171ms | Github | 2.67 MB/s | 异常 | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 45 | 176ms | Github | 1.86 MB/s | 异常 | `https://github.mlmle.cn` | 通用代理 |
| 46 | 190ms | Gh | 1.09 MB/s | 异常 | `https://gh.idayer.com` | 通用代理 |
| 47 | 231ms | Github | 2.58 MB/s | 异常 | `https://github.1ms.xx.kg` | 通用代理 |
| 48 | 319ms | CrashMC CDN | 0.59 MB/s | 异常 | `https://cdn.crashmc.com` | 通用代理 |
| 49 | 438ms | Hub | 0.29 MB/s | 异常 | `https://hub.glowp.xyz` | 通用代理 |
| 50 | 614ms | Ghproxy | 0.34 MB/s | 异常 | `https://ghproxy.053000.xyz` | 通用代理 |
| 51 | 799ms | G | 0.23 MB/s | 异常 | `https://g.blfrp.cn` | 通用代理 |


### ⚠️ 不稳定节点（2 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Github (`github-dpik-top`) | 24 次 |
| Gh (`gh-qninq-cn`) | 2 次 |


</details>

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
2. active-nodes.json 中的节点均通过内容校验；mirrors.json 只收录通过内容校验的节点，直接按 capabilities 过滤
3. 需要分段下载时要求 range_ok 为 true，至少避开 range_ok 为 false 的节点
4. 需要特定形态（release / raw / clone / api）先按 capabilities 过滤，镜像与直连同场竞速
5. 依次尝试，失败切换到下一个；都不优于直连时直接走直连
```

### 3. 拼接 URL

```
# 通用代理（release/archive/blob/raw）
https://<node-url>/https://github.com/owner/repo/releases/download/v1.0/file.zip

# CDN Raw（仅小文件，不支持 release）
https://cdn.jsdelivr.net/gh/owner/repo@main/file.json

# Git Clone
git clone https://<node-url>/github.com/owner/repo.git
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
- `range_ok`：是否通过 512KB Range 分段校验；`active-nodes.json` 仅收录支持分段的节点，`mirrors.json` 中异常节点仍可用于单流
- `url_template` / `url_template_policy`：见上一步，决定这个节点怎么拼
- `attribution_required` / `attribution_text` / `attribution_url`：必现字段，接入方要在设置或关于页显示这段文字
- `last_verified_at` / `failure_reasons`（active-nodes.json、mirrors.json）：最近一次通过校验的时间与失败原因；完整巡检状态见 status.json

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

## 开发与测试

- 客户端源码、Android / CLI 构建与测试命令见 [client/README.md](client/README.md)。
- 仓库数据与脚本测试：`python3 -m pytest -q`、`node tests/test_web.js`、`node services/feedback-relay/test.mjs`、`python3 scripts/validate.py`。
- 目录约定见 [docs/repo-layout.md](docs/repo-layout.md)，反馈中继说明见 [docs/feedback-relay.md](docs/feedback-relay.md)。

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
  4. 自动重新生成本 README、active-nodes、mirrors、bootstrap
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
