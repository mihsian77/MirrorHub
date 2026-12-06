# MirrorHub

GitHub 加速节点维护仓库：自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址、浏览节点看板、按仓库拉近期产物）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-06T23:59:01Z**，定时刷新。当前 ✅ **74** 通过校验 / ⚠️ **156** 不稳定 / ⚰️ **5016** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **231 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 71ms | V6 | 2.96 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 74ms | Edgeone | 2.68 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 3 | 78ms | V4 | 2.29 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 4 | 82ms | Cdn | 2.81 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 5 | 84ms | Axisnow | 2.83 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 6 | 97ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 7 | 109ms | Gh | 2.84 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 8 | 110ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 9 | 112ms | Git | 2.31 MB/s | `https://git.820828.xyz` | 通用代理 |
| 10 | 112ms | Github | 2.76 MB/s | `https://github.880824.xyz` | 通用代理 |
| 11 | 113ms | Gp | 2.99 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 12 | 114ms | Github | 2.37 MB/s | `https://github.788787.xyz` | 通用代理 |
| 13 | 114ms | Github | 2.73 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 14 | 115ms | Hub | 2.66 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 15 | 120ms | Edgeone | 1.97 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 16 | 120ms | Gh | 0.99 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 17 | 121ms | Git | 2.77 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 18 | 122ms | Cdn | 1.6 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 19 | 122ms | Gh | 2.51 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 20 | 123ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 21 | 126ms | Github | 2.99 MB/s | `https://github.ihnic.com` | 通用代理 |
| 22 | 130ms | Github | 2.13 MB/s | `https://github.boringhex.top` | 通用代理 |
| 23 | 134ms | Proxy | 2.84 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 24 | 138ms | Jiashu | 2.91 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 25 | 139ms | Github | 2.76 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 26 | 139ms | Tvv | 0.82 MB/s | `https://tvv.tw` | 通用代理 |
| 27 | 140ms | Github | 2.4 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 28 | 141ms | Hk | 1.39 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 29 | 144ms | Ghproxy | 2.65 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 30 | 150ms | GH Monlor | 0.99 MB/s | `https://gh.monlor.com` | 通用代理 |
| 31 | 158ms | GH-Proxy | 1.6 MB/s | `https://gh-proxy.com` | 通用代理 |
| 32 | 161ms | Ggg | 1.43 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 33 | 161ms | Github | 2.77 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 34 | 162ms | Github | 2.32 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 35 | 166ms | V6 | 1.86 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 36 | 170ms | Gh | 2.18 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 37 | 172ms | GH-Proxy Org | 1.62 MB/s | `https://gh-proxy.org` | 通用代理 |
| 38 | 179ms | FastGit CC | 1.2 MB/s | `https://fastgit.cc` | 通用代理 |
| 39 | 185ms | Fastfile | 1.43 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 40 | 193ms | CrashMC CDN | 1.34 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 41 | 194ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 42 | 202ms | Getgit | 3.17 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 43 | 209ms | Gh | 1.39 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 44 | 226ms | Ghm | 0.82 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 45 | 238ms | Ghproxy | 0.63 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 46 | 239ms | Ghproxy | 1.01 MB/s | `https://ghproxy.vip` | 通用代理 |
| 47 | 252ms | Proxy | 1.01 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 48 | 265ms | YYLX Git | 1.13 MB/s | `https://git.yylx.win` | 通用代理 |
| 49 | 277ms | Cfkua | 2.42 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 50 | 296ms | GHFast | 0.72 MB/s | `https://ghfast.top` | 通用代理 |
| 51 | 306ms | Gh | 1.05 MB/s | `https://gh.noki.icu` | 通用代理 |
| 52 | 327ms | Ghproxy | 0.66 MB/s | `https://ghproxy.it` | 通用代理 |
| 53 | 327ms | Github | 0.34 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 54 | 338ms | Gh | 1.05 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 55 | 341ms | Ghproxy | 1.06 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 56 | 346ms | Ghproxy | 0.45 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 57 | 378ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 58 | 399ms | Hub | 0.36 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 59 | 448ms | Gh | 0.61 MB/s | `https://gh.39.al` | 通用代理 |
| 60 | 482ms | Gh | 0.79 MB/s | `https://gh.dpik.top` | 通用代理 |
| 61 | 570ms | Github | 0.26 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 62 | 574ms | GHProxy Net | 0.11 MB/s | `https://ghproxy.net` | 通用代理 |
| 63 | 582ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 64 | 640ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 65 | 661ms | Gh | 0.94 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 66 | 721ms | Ghproxy | 0.28 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 67 | 783ms | Ednovas Mirror | 0.14 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 68 | 814ms | Sina | 0.79 MB/s | `https://sina.dev` | 通用代理 |
| 69 | 1036ms | Git | 0.34 MB/s | `https://git.669966.xyz` | 通用代理 |
| 70 | 1252ms | Gitproxy | 0.41 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 71 | 1400ms | G | 0.2 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 72 | 1453ms | Wget | 0.03 MB/s | `https://wget.la` | 通用代理 |
| 73 | 3484ms | GHProxy MonkeyRay | 0.08 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 74 | 3570ms | GH Nxnow | 0.37 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 75 | 6819ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（156 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GHFile Geekertao (`ghfile-geekertao-top`) | 2 次 |
| GitClone (`gitclone-com`) | 6 次 |
| Gh (`gh-idayer-com`) | 2 次 |
| Gh (`gh-padao-fun`) | 5 次 |
| Ghproxy (`ghproxy-imciel-com`) | 1 次 |
| Git (`git-tangbai-cc`) | 7 次 |
| Kenyu (`kenyu-ggff-net`) | 13 次 |
| Yourdomain (`yourdomain-com`) | 17 次 |
| Atomgit (`atomgit-com`) | 17 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 17 次 |
| Proxy (`proxy-vvvv-ee`) | 3 次 |
| Mimo (`mimo-mi-com`) | 17 次 |
| Terranor (`terranor-no`) | 17 次 |
| Manual (`manual-getsurfboard-com`) | 17 次 |
| Code (`code-leez-tech`) | 21 次 |
| Fastgpt (`fastgpt-leez-tech`) | 20 次 |
| Status (`status-leez-tech`) | 21 次 |
| Ark (`ark-intel-com`) | 23 次 |
| Gitcode (`gitcode-com`) | 17 次 |
| Ccgather (`ccgather-com`) | 17 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 17 次 |
| Demo (`demo-whodb-com`) | 17 次 |
| Hevolve (`hevolve-ai`) | 17 次 |
| Internhack (`internhack-xyz`) | 17 次 |
| Local-mcp (`local-mcp-com`) | 17 次 |
| Memstack (`memstack-pro`) | 17 次 |
| Os (`os-ryo-lu`) | 17 次 |
| Sprite (`sprite-gorest-ai`) | 17 次 |
| Caiji (`caiji-cyou`) | 17 次 |
| Console (`console-cloud-tencent-com`) | 17 次 |
| Sonarcloud (`sonarcloud-io`) | 17 次 |
| Electronforge (`electronforge-io`) | 17 次 |
| Provider (`provider-com`) | 17 次 |
| Tcl (`tcl-tk`) | 24 次 |
| Console (`console-tencentcloud-com`) | 17 次 |
| Doc (`doc-libsodium-org`) | 17 次 |
| Gh (`gh-ddlc-top`) | 7 次 |
| Github (`github-dpik-top`) | 7 次 |
| Cs (`cs-waikato-ac-nz`) | 17 次 |
| Db (`db-jodd-org`) | 17 次 |
| Developer (`developer-jdcloud-com`) | 17 次 |
| Docs (`docs-chartsql-com`) | 17 次 |
| Lagarto (`lagarto-jodd-org`) | 17 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 17 次 |
| Maplesoft (`maplesoft-com`) | 17 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 17 次 |
| Petite (`petite-jodd-org`) | 17 次 |
| Primeton (`primeton-com`) | 17 次 |
| Props (`props-jodd-org`) | 17 次 |
| Proxetta (`proxetta-jodd-org`) | 17 次 |
| Pulse-commerce (`pulse-commerce-com`) | 17 次 |
| Wiki (`wiki-wocommunity-org`) | 17 次 |
| Chatgpt (`chatgpt-com`) | 17 次 |
| Jwebmp (`jwebmp-com`) | 17 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 17 次 |
| Ngrok (`ngrok-com`) | 17 次 |
| R (`r-jina-ai`) | 16 次 |
| Gh (`gh-chjina-com`) | 1 次 |
| Ghp (`ghp-keleyaa-com`) | 2 次 |
| Aov (`aov-cc`) | 17 次 |
| Opencv (`opencv-org`) | 17 次 |
| Xget (`xget-xi-xu-me`) | 17 次 |
| 53kf (`53kf-com`) | 17 次 |
| Agent (`agent-xfyun-cn`) | 17 次 |
| Agents (`agents-baidu-com`) | 17 次 |
| Aidaxue (`aidaxue-com`) | 17 次 |
| Aigc (`aigc-baidu-com`) | 17 次 |
| Betteryeah (`betteryeah-com`) | 27 次 |
| Biaodaren (`biaodaren-manaont-com`) | 17 次 |
| Boomy (`boomy-com`) | 17 次 |
| Chanjing (`chanjing-cc`) | 17 次 |
| Chat (`chat-openai-com`) | 17 次 |
| Chatglm (`chatglm-cn`) | 17 次 |
| Claid (`claid-ai`) | 17 次 |
| Class (`class-hujiang-com`) | 17 次 |
| Danjuanapp (`danjuanapp-com`) | 17 次 |
| Data (`data-xiguaji-com`) | 17 次 |
| Designer (`designer-microsoft-com`) | 17 次 |
| Dezgo (`dezgo-com`) | 17 次 |
| Digen (`digen-ai`) | 17 次 |
| Docmee (`docmee-cn`) | 17 次 |
| Douchacha (`douchacha-com`) | 17 次 |
| Eudic (`eudic-net`) | 19 次 |
| Fanyi (`fanyi-xfyun-cn`) | 17 次 |
| Fanyi (`fanyi-youdao-com`) | 17 次 |
| Flowus (`flowus-cn`) | 17 次 |
| Genmo (`genmo-ai`) | 26 次 |
| Hiecho (`hiecho-youdao-com`) | 17 次 |
| Icourse163 (`icourse163-org`) | 17 次 |
| Koyfin (`koyfin-com`) | 17 次 |
| Langgpt (`langgpt-ai`) | 17 次 |
| Maas (`maas-xfyun-cn`) | 17 次 |
| Miocai (`miocai-com`) | 17 次 |
| Mixo (`mixo-io`) | 26 次 |
| N (`n-cn`) | 17 次 |
| One (`one-alimama-com`) | 17 次 |
| Pdf365 (`pdf365-cn`) | 17 次 |
| Polyv (`polyv-net`) | 17 次 |
| Ppt (`ppt-101-com`) | 17 次 |
| Publer (`publer-com`) | 17 次 |
| Qian-gua (`qian-gua-com`) | 17 次 |
| Reamaze (`reamaze-com`) | 17 次 |
| Seekout (`seekout-com`) | 17 次 |
| Sinoclick (`sinoclick-com`) | 17 次 |
| Stepfun (`stepfun-com`) | 17 次 |
| Tools (`tools-pdf24-org`) | 17 次 |
| Tubebuddy (`tubebuddy-com`) | 17 次 |
| Web (`web-baimiaoapp-com`) | 17 次 |
| Wrd (`wrd-cn`) | 17 次 |
| Wxb (`wxb-com`) | 17 次 |
| Xd (`xd-newrank-cn`) | 17 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 17 次 |
| Xiaoi (`xiaoi-com`) | 17 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 17 次 |
| Yuanqi (`yuanqi-tencent-com`) | 17 次 |
| Yunzhiai (`yunzhiai-cn`) | 18 次 |
| Zhaopin (`zhaopin-com`) | 17 次 |
| Zhibojiajia (`zhibojiajia-com`) | 17 次 |
| Zj (`zj-xfyun-cn`) | 17 次 |
| Zhipin (`zhipin-com`) | 17 次 |
| Panjaya (`panjaya-ai`) | 17 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 7 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 7 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 7 次 |
| Apifile (`apifile-woozooo-com`) | 25 次 |
| Zlib (`zlib-net`) | 17 次 |
| Doxygen (`doxygen-nl`) | 17 次 |
| Ai-solutions (`ai-solutions-com`) | 17 次 |
| Allatori (`allatori-com`) | 17 次 |
| Dbvis (`dbvis-com`) | 17 次 |
| Exceljava (`exceljava-com`) | 17 次 |
| Itemanalysis (`itemanalysis-com`) | 17 次 |
| Knopflerfish (`knopflerfish-org`) | 17 次 |
| Randelshofer (`randelshofer-ch`) | 17 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 17 次 |
| Singularsys (`singularsys-com`) | 17 次 |
| Voltactivedata (`voltactivedata-com`) | 17 次 |
| Bito (`bito-ai`) | 17 次 |
| Git (`git-blob42-xyz`) | 17 次 |
| Cors (`cors-isteed-cc`) | 2 次 |
| Langfuse (`langfuse-com`) | 17 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 17 次 |
| Gofile (`gofile-io`) | 17 次 |
| Paperscope (`paperscope-ai`) | 17 次 |
| Higson (`higson-io`) | 17 次 |
| Quantnet (`quantnet-com`) | 19 次 |
| Privacy (`privacy-qq-com`) | 17 次 |
| Benlester (`benlester-me`) | 17 次 |
| Github-proxy (`github-proxy-com`) | 17 次 |
| Preemptive (`preemptive-com`) | 17 次 |
| Travis-ci (`travis-ci-com`) | 17 次 |
| Gowinston (`gowinston-ai`) | 17 次 |
| Img (`img-yourdomain-com`) | 17 次 |
| Sora (`sora-chatgpt-com`) | 20 次 |
| Nvaccess (`nvaccess-org`) | 17 次 |
| Zhida (`zhida-zhihu-com`) | 17 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 224 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **231** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5016 个）。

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
