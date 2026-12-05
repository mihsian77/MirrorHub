# MirrorHub

GitHub 加速节点维护仓库：自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址、浏览节点看板、按仓库拉近期产物）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-05T19:56:19Z**，定时刷新。当前 ✅ **74** 通过校验 / ⚠️ **159** 不稳定 / ⚰️ **4983** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **234 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 72ms | Cdn | 2.79 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 2 | 82ms | V4 | 2.61 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 3 | 82ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 4 | 84ms | Edgeone | 3.34 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 5 | 85ms | V6 | 3.84 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 6 | 92ms | Axisnow | 2.8 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 7 | 114ms | Cdn | 2.14 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 8 | 117ms | Edgeone | 1.7 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 9 | 118ms | Github | 2.65 MB/s | `https://github.880824.xyz` | 通用代理 |
| 10 | 125ms | Github | 3.18 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 11 | 126ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 12 | 130ms | Git | 2.88 MB/s | `https://git.820828.xyz` | 通用代理 |
| 13 | 130ms | Github | 2.85 MB/s | `https://github.788787.xyz` | 通用代理 |
| 14 | 131ms | Hub | 2.36 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 15 | 132ms | Gh | 3.01 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 16 | 133ms | Gh | 2.48 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 17 | 135ms | Gp | 3.79 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 18 | 136ms | Git | 3.09 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 19 | 136ms | Github | 2.55 MB/s | `https://github.ihnic.com` | 通用代理 |
| 20 | 137ms | Github | 1.96 MB/s | `https://github.boringhex.top` | 通用代理 |
| 21 | 137ms | Proxy | 3.57 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 22 | 142ms | GH Monlor | 1.7 MB/s | `https://gh.monlor.com` | 通用代理 |
| 23 | 143ms | Tvv | 2.29 MB/s | `https://tvv.tw` | 通用代理 |
| 24 | 145ms | Gh | 2.87 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 25 | 145ms | Hk | 2.04 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 26 | 148ms | Jiashu | 2.03 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 27 | 148ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 28 | 150ms | GH-Proxy | 1.88 MB/s | `https://gh-proxy.com` | 通用代理 |
| 29 | 153ms | Ghproxy | 2.35 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 30 | 154ms | GH-Proxy Org | 1.67 MB/s | `https://gh-proxy.org` | 通用代理 |
| 31 | 170ms | Ggg | 2.49 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 32 | 170ms | Github | 2.74 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 33 | 172ms | Gh | 0.62 MB/s | `https://gh.chjina.com` | 通用代理 |
| 34 | 181ms | Github | 2.54 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 35 | 186ms | V6 | 0.67 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 36 | 187ms | FastGit CC | 1.75 MB/s | `https://fastgit.cc` | 通用代理 |
| 37 | 188ms | Github | 2.37 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 38 | 194ms | Gh | 2.41 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 39 | 194ms | Github | 2.46 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 40 | 209ms | CrashMC CDN | 2.18 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 41 | 214ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 42 | 219ms | Ghm | 0.71 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 43 | 223ms | Gh | 0.33 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 44 | 230ms | Ghproxy | 0.69 MB/s | `https://ghproxy.vip` | 通用代理 |
| 45 | 238ms | Proxy | 1.67 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 46 | 242ms | Ghproxy | 0.5 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 47 | 242ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 48 | 244ms | Fastfile | 2.14 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 49 | 268ms | Getgit | 3.3 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 50 | 268ms | Github | 0.17 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 51 | 288ms | GHFast | 0.58 MB/s | `https://ghfast.top` | 通用代理 |
| 52 | 310ms | Ghproxy | 0.67 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 53 | 313ms | Gh | 0.65 MB/s | `https://gh.noki.icu` | 通用代理 |
| 54 | 315ms | Ghproxy | 0.56 MB/s | `https://ghproxy.it` | 通用代理 |
| 55 | 329ms | Cfkua | 2.43 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 56 | 334ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 57 | 342ms | Ghproxy | 2.47 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 58 | 348ms | YYLX Git | 1.0 MB/s | `https://git.yylx.win` | 通用代理 |
| 59 | 384ms | Gh | 0.74 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 60 | 402ms | Hub | 0.38 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 61 | 430ms | Gh | 0.55 MB/s | `https://gh.39.al` | 通用代理 |
| 62 | 462ms | Gh | 0.89 MB/s | `https://gh.dpik.top` | 通用代理 |
| 63 | 586ms | GHProxy Net | 0.3 MB/s | `https://ghproxy.net` | 通用代理 |
| 64 | 630ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 65 | 655ms | Ednovas Mirror | 0.19 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 66 | 682ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 67 | 696ms | Gh | 1.4 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 68 | 724ms | Ghproxy | 0.27 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 69 | 892ms | Github | 0.36 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 70 | 1168ms | Gitproxy | 0.09 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 71 | 1345ms | Wget | 0.03 MB/s | `https://wget.la` | 通用代理 |
| 72 | 1699ms | G | 0.16 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 73 | 3083ms | GHProxy MonkeyRay | 0.09 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 74 | 3572ms | GH Nxnow | 0.02 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 75 | 6825ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（159 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GHFile Geekertao (`ghfile-geekertao-top`) | 1 次 |
| GitClone (`gitclone-com`) | 3 次 |
| Gh (`gh-idayer-com`) | 1 次 |
| Gh (`gh-padao-fun`) | 2 次 |
| Ghproxy (`ghproxy-imciel-com`) | 1 次 |
| Git (`git-669966-xyz`) | 1 次 |
| Git (`git-tangbai-cc`) | 4 次 |
| Kenyu (`kenyu-ggff-net`) | 10 次 |
| Yourdomain (`yourdomain-com`) | 14 次 |
| Atomgit (`atomgit-com`) | 14 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 14 次 |
| Mimo (`mimo-mi-com`) | 14 次 |
| Terranor (`terranor-no`) | 14 次 |
| Manual (`manual-getsurfboard-com`) | 14 次 |
| Code (`code-leez-tech`) | 18 次 |
| Fastgpt (`fastgpt-leez-tech`) | 17 次 |
| Status (`status-leez-tech`) | 18 次 |
| Ark (`ark-intel-com`) | 20 次 |
| Gitcode (`gitcode-com`) | 14 次 |
| Ccgather (`ccgather-com`) | 14 次 |
| Clayrune (`clayrune-io`) | 25 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 14 次 |
| Demo (`demo-whodb-com`) | 14 次 |
| Hevolve (`hevolve-ai`) | 14 次 |
| Internhack (`internhack-xyz`) | 14 次 |
| Local-mcp (`local-mcp-com`) | 14 次 |
| Memstack (`memstack-pro`) | 14 次 |
| Os (`os-ryo-lu`) | 14 次 |
| Sprite (`sprite-gorest-ai`) | 14 次 |
| Caiji (`caiji-cyou`) | 14 次 |
| Console (`console-cloud-tencent-com`) | 14 次 |
| Sonarcloud (`sonarcloud-io`) | 14 次 |
| Electronforge (`electronforge-io`) | 14 次 |
| Sina (`sina-dev`) | 12 次 |
| Provider (`provider-com`) | 14 次 |
| Tcl (`tcl-tk`) | 21 次 |
| Console (`console-tencentcloud-com`) | 14 次 |
| Doc (`doc-libsodium-org`) | 14 次 |
| Gh (`gh-ddlc-top`) | 4 次 |
| Github (`github-dpik-top`) | 4 次 |
| Code (`code-usgs-gov`) | 26 次 |
| Cs (`cs-waikato-ac-nz`) | 14 次 |
| Db (`db-jodd-org`) | 14 次 |
| Developer (`developer-jdcloud-com`) | 14 次 |
| Docs (`docs-chartsql-com`) | 14 次 |
| Lagarto (`lagarto-jodd-org`) | 14 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 14 次 |
| Maplesoft (`maplesoft-com`) | 14 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 14 次 |
| Petite (`petite-jodd-org`) | 14 次 |
| Primeton (`primeton-com`) | 14 次 |
| Props (`props-jodd-org`) | 14 次 |
| Proxetta (`proxetta-jodd-org`) | 14 次 |
| Pulse-commerce (`pulse-commerce-com`) | 14 次 |
| Wiki (`wiki-wocommunity-org`) | 14 次 |
| Chatgpt (`chatgpt-com`) | 14 次 |
| Jwebmp (`jwebmp-com`) | 14 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 14 次 |
| Ngrok (`ngrok-com`) | 14 次 |
| R (`r-jina-ai`) | 13 次 |
| Ghp (`ghp-keleyaa-com`) | 1 次 |
| Aov (`aov-cc`) | 14 次 |
| Opencv (`opencv-org`) | 14 次 |
| Xget (`xget-xi-xu-me`) | 14 次 |
| 53kf (`53kf-com`) | 14 次 |
| Agent (`agent-xfyun-cn`) | 14 次 |
| Agents (`agents-baidu-com`) | 14 次 |
| Aidaxue (`aidaxue-com`) | 14 次 |
| Aigc (`aigc-baidu-com`) | 14 次 |
| Betteryeah (`betteryeah-com`) | 24 次 |
| Biaodaren (`biaodaren-manaont-com`) | 14 次 |
| Boomy (`boomy-com`) | 14 次 |
| Chanjing (`chanjing-cc`) | 14 次 |
| Chat (`chat-openai-com`) | 14 次 |
| Chatglm (`chatglm-cn`) | 14 次 |
| Claid (`claid-ai`) | 14 次 |
| Class (`class-hujiang-com`) | 14 次 |
| Danjuanapp (`danjuanapp-com`) | 14 次 |
| Data (`data-xiguaji-com`) | 14 次 |
| Designer (`designer-microsoft-com`) | 14 次 |
| Dezgo (`dezgo-com`) | 14 次 |
| Digen (`digen-ai`) | 14 次 |
| Docmee (`docmee-cn`) | 14 次 |
| Douchacha (`douchacha-com`) | 14 次 |
| Eudic (`eudic-net`) | 16 次 |
| Fanyi (`fanyi-xfyun-cn`) | 14 次 |
| Fanyi (`fanyi-youdao-com`) | 14 次 |
| Flowus (`flowus-cn`) | 14 次 |
| Genmo (`genmo-ai`) | 23 次 |
| Hiecho (`hiecho-youdao-com`) | 14 次 |
| Icourse163 (`icourse163-org`) | 14 次 |
| Koyfin (`koyfin-com`) | 14 次 |
| Langgpt (`langgpt-ai`) | 14 次 |
| Maas (`maas-xfyun-cn`) | 14 次 |
| Miocai (`miocai-com`) | 14 次 |
| Mixo (`mixo-io`) | 23 次 |
| N (`n-cn`) | 14 次 |
| One (`one-alimama-com`) | 14 次 |
| Pdf365 (`pdf365-cn`) | 14 次 |
| Polyv (`polyv-net`) | 14 次 |
| Ppt (`ppt-101-com`) | 14 次 |
| Publer (`publer-com`) | 14 次 |
| Qian-gua (`qian-gua-com`) | 14 次 |
| Reamaze (`reamaze-com`) | 14 次 |
| Seekout (`seekout-com`) | 14 次 |
| Sinoclick (`sinoclick-com`) | 14 次 |
| Stepfun (`stepfun-com`) | 14 次 |
| Tools (`tools-pdf24-org`) | 14 次 |
| Tubebuddy (`tubebuddy-com`) | 14 次 |
| Web (`web-baimiaoapp-com`) | 14 次 |
| Wrd (`wrd-cn`) | 14 次 |
| Wxb (`wxb-com`) | 14 次 |
| Xd (`xd-newrank-cn`) | 14 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 14 次 |
| Xiaoi (`xiaoi-com`) | 14 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 14 次 |
| Yuanqi (`yuanqi-tencent-com`) | 14 次 |
| Yunzhiai (`yunzhiai-cn`) | 15 次 |
| Zh (`zh-d2l-ai`) | 25 次 |
| Zhaopin (`zhaopin-com`) | 14 次 |
| Zhibojiajia (`zhibojiajia-com`) | 14 次 |
| Zj (`zj-xfyun-cn`) | 14 次 |
| Zhipin (`zhipin-com`) | 14 次 |
| Panjaya (`panjaya-ai`) | 14 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 4 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 4 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 4 次 |
| Apifile (`apifile-woozooo-com`) | 22 次 |
| Zlib (`zlib-net`) | 14 次 |
| Doxygen (`doxygen-nl`) | 14 次 |
| Ai-solutions (`ai-solutions-com`) | 14 次 |
| Allatori (`allatori-com`) | 14 次 |
| Dbvis (`dbvis-com`) | 14 次 |
| Exceljava (`exceljava-com`) | 14 次 |
| Itemanalysis (`itemanalysis-com`) | 14 次 |
| Knopflerfish (`knopflerfish-org`) | 14 次 |
| Randelshofer (`randelshofer-ch`) | 14 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 14 次 |
| Singularsys (`singularsys-com`) | 14 次 |
| Voltactivedata (`voltactivedata-com`) | 14 次 |
| Bito (`bito-ai`) | 14 次 |
| Git (`git-blob42-xyz`) | 14 次 |
| Cors (`cors-isteed-cc`) | 1 次 |
| Langfuse (`langfuse-com`) | 14 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 14 次 |
| Gofile (`gofile-io`) | 14 次 |
| Paperscope (`paperscope-ai`) | 14 次 |
| Higson (`higson-io`) | 14 次 |
| Quantnet (`quantnet-com`) | 16 次 |
| Privacy (`privacy-qq-com`) | 14 次 |
| Benlester (`benlester-me`) | 14 次 |
| Github-proxy (`github-proxy-com`) | 14 次 |
| Preemptive (`preemptive-com`) | 14 次 |
| Travis-ci (`travis-ci-com`) | 14 次 |
| Gowinston (`gowinston-ai`) | 14 次 |
| Img (`img-yourdomain-com`) | 14 次 |
| Sora (`sora-chatgpt-com`) | 17 次 |
| Nvaccess (`nvaccess-org`) | 14 次 |
| Zhida (`zhida-zhihu-com`) | 14 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 227 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **234** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（4983 个）。

## 快速接入

### 1. 拉取配置

```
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

## 自动维护机制

```
每 6 小时（GitHub Actions）:
  1. 同步节点 ← 从来源仓库拉取 + Code Search 发现新域名
  2. 测速所有节点（含待验证的）← 并发测 raw+release，比对返回内容；校验通过的再补测 clone / api
  3. 更新状态:
     - 新节点测速成功 → 自动加入 nodes.json
     - 连续失败 → 标记 unstable，接入项目自动过滤
     - 内容校验连错两轮 → 直接退役进 graveyard（落地页伪装不必等网络超时）
     - 网络类连续失败多轮 → 移入 graveyard
     - 不稳定节点测速成功 → 恢复 online
  4. 自动重新生成本 README（节点排行实时更新）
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
