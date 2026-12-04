# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址、浏览节点看板、按仓库拉近期产物）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-03T06:21:05Z**，定时刷新。当前 ✅ **83** 通过校验 / ⚠️ **153** 不稳定 / ⚰️ **4970** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **237 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 63ms | Cdn | 4.59 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 2 | 76ms | V6 | 4.58 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 3 | 76ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 4 | 77ms | V4 | 4.23 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 5 | 88ms | Edgeone | 3.45 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 6 | 94ms | Axisnow | 4.15 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 7 | 101ms | Cdn | 2.83 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 8 | 112ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 9 | 114ms | Edgeone | 2.8 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 10 | 119ms | Ghp | 3.7 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 11 | 124ms | Github | 0.42 MB/s | `https://github.880824.xyz` | 通用代理 |
| 12 | 128ms | Gh | 2.98 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 13 | 129ms | Github | 3.57 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 14 | 130ms | Hub | 3.99 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 15 | 131ms | Git | 3.92 MB/s | `https://git.820828.xyz` | 通用代理 |
| 16 | 131ms | Github | 3.65 MB/s | `https://github.788787.xyz` | 通用代理 |
| 17 | 132ms | Proxy | 3.05 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 18 | 136ms | Gh | 3.44 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 19 | 136ms | Tvv | 2.96 MB/s | `https://tvv.tw` | 通用代理 |
| 20 | 138ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 21 | 138ms | Github | 3.06 MB/s | `https://github.ihnic.com` | 通用代理 |
| 22 | 139ms | Github | 3.46 MB/s | `https://github.boringhex.top` | 通用代理 |
| 23 | 141ms | Hk | 1.81 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 24 | 142ms | Git | 3.58 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 25 | 142ms | Gp | 3.56 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 26 | 143ms | Ghproxy | 3.38 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 27 | 147ms | Gh | 2.91 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 28 | 147ms | Jiashu | 4.01 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 29 | 150ms | GH Monlor | 0.98 MB/s | `https://gh.monlor.com` | 通用代理 |
| 30 | 154ms | V6 | 3.19 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 31 | 155ms | GH-Proxy | 1.13 MB/s | `https://gh-proxy.com` | 通用代理 |
| 32 | 158ms | GH-Proxy Org | 1.15 MB/s | `https://gh-proxy.org` | 通用代理 |
| 33 | 159ms | Ggg | 3.69 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 34 | 164ms | Github | 3.85 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 35 | 167ms | Github | 3.87 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 36 | 167ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 37 | 168ms | Cors | 2.31 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 38 | 168ms | Gh | 2.6 MB/s | `https://gh.chjina.com` | 通用代理 |
| 39 | 176ms | Github | 3.09 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 40 | 179ms | Gh | 3.06 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 41 | 179ms | Proxy | 2.18 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 42 | 182ms | Github | 3.76 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 43 | 185ms | Ghproxy | 1.01 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 44 | 190ms | FastGit CC | 0.96 MB/s | `https://fastgit.cc` | 通用代理 |
| 45 | 203ms | Gh | 0.75 MB/s | `https://gh.idayer.com` | 通用代理 |
| 46 | 203ms | Github | 0.06 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 47 | 206ms | Gh | 1.52 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 48 | 216ms | CrashMC CDN | 0.92 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 49 | 220ms | Ghproxy | 0.85 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 50 | 230ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 51 | 232ms | Ghproxy | 0.98 MB/s | `https://ghproxy.vip` | 通用代理 |
| 52 | 234ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 53 | 247ms | Fastfile | 1.66 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 54 | 249ms | GHFast | 0.71 MB/s | `https://ghfast.top` | 通用代理 |
| 55 | 256ms | Getgit | 3.1 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 56 | 263ms | Ghm | 2.48 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 57 | 275ms | Ghproxy | 0.72 MB/s | `https://ghproxy.it` | 通用代理 |
| 58 | 309ms | Gh | 0.7 MB/s | `https://gh.padao.fun` | 通用代理 |
| 59 | 312ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 60 | 316ms | YYLX Git | 0.76 MB/s | `https://git.yylx.win` | 通用代理 |
| 61 | 325ms | Cfkua | 2.74 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 62 | 329ms | Gh | 0.66 MB/s | `https://gh.noki.icu` | 通用代理 |
| 63 | 363ms | Ghproxy | 0.61 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 64 | 369ms | Gh | 1.25 MB/s | `https://gh.39.al` | 通用代理 |
| 65 | 379ms | Gh | 0.64 MB/s | `https://gh.dpik.top` | 通用代理 |
| 66 | 399ms | Gh | 0.68 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 67 | 447ms | Hub | 0.27 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 68 | 471ms | Ednovas Mirror | 0.4 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 69 | 482ms | GHProxy Net | - | `https://ghproxy.net` | 通用代理 |
| 70 | 629ms | GHFile Geekertao | 0.72 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 71 | 670ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 72 | 705ms | Ghproxy | 0.42 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 73 | 729ms | Gh | 1.01 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 74 | 790ms | Gitproxy | 0.26 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 75 | 840ms | Git | 0.14 MB/s | `https://git.669966.xyz` | 通用代理 |
| 76 | 873ms | Github | 0.73 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 77 | 1173ms | Web | 0.2 MB/s | `https://web.archive.org` | 通用代理 |
| 78 | 1396ms | Wget | 0.18 MB/s | `https://wget.la` | 通用代理 |
| 79 | 1491ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 80 | 1571ms | GH Nxnow | 0.02 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 81 | 1922ms | G | 0.23 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 82 | 2772ms | GHProxy MonkeyRay | 0.07 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 83 | 2942ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 84 | 6924ms | Proxy | - | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（153 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Git (`git-tangbai-cc`) | 1 次 |
| Kenyu (`kenyu-ggff-net`) | 7 次 |
| Yourdomain (`yourdomain-com`) | 11 次 |
| Atomgit (`atomgit-com`) | 11 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 11 次 |
| Mimo (`mimo-mi-com`) | 11 次 |
| Terranor (`terranor-no`) | 11 次 |
| Manual (`manual-getsurfboard-com`) | 11 次 |
| Code (`code-leez-tech`) | 15 次 |
| Fastgpt (`fastgpt-leez-tech`) | 14 次 |
| Status (`status-leez-tech`) | 15 次 |
| Ark (`ark-intel-com`) | 17 次 |
| Gitcode (`gitcode-com`) | 11 次 |
| Ccgather (`ccgather-com`) | 11 次 |
| Clayrune (`clayrune-io`) | 22 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 11 次 |
| Demo (`demo-whodb-com`) | 11 次 |
| Hevolve (`hevolve-ai`) | 11 次 |
| Internhack (`internhack-xyz`) | 11 次 |
| Local-mcp (`local-mcp-com`) | 11 次 |
| Memstack (`memstack-pro`) | 11 次 |
| Os (`os-ryo-lu`) | 11 次 |
| Sprite (`sprite-gorest-ai`) | 11 次 |
| Bks (`bks-indevs-in`) | 11 次 |
| Caiji (`caiji-cyou`) | 11 次 |
| Console (`console-cloud-tencent-com`) | 11 次 |
| Sonarcloud (`sonarcloud-io`) | 11 次 |
| Electronforge (`electronforge-io`) | 11 次 |
| Adult (`adult-contents-fc2-com`) | 11 次 |
| Sina (`sina-dev`) | 9 次 |
| Provider (`provider-com`) | 11 次 |
| Tcl (`tcl-tk`) | 18 次 |
| Console (`console-tencentcloud-com`) | 11 次 |
| Doc (`doc-libsodium-org`) | 11 次 |
| Gh (`gh-ddlc-top`) | 1 次 |
| Github (`github-dpik-top`) | 1 次 |
| Code (`code-usgs-gov`) | 23 次 |
| Cs (`cs-waikato-ac-nz`) | 11 次 |
| Db (`db-jodd-org`) | 11 次 |
| Developer (`developer-jdcloud-com`) | 11 次 |
| Docs (`docs-chartsql-com`) | 11 次 |
| Lagarto (`lagarto-jodd-org`) | 11 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 11 次 |
| Maplesoft (`maplesoft-com`) | 11 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 11 次 |
| Petite (`petite-jodd-org`) | 11 次 |
| Primeton (`primeton-com`) | 11 次 |
| Props (`props-jodd-org`) | 11 次 |
| Proxetta (`proxetta-jodd-org`) | 11 次 |
| Pulse-commerce (`pulse-commerce-com`) | 11 次 |
| Wiki (`wiki-wocommunity-org`) | 11 次 |
| Chatgpt (`chatgpt-com`) | 11 次 |
| Jwebmp (`jwebmp-com`) | 11 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 11 次 |
| Ngrok (`ngrok-com`) | 11 次 |
| R (`r-jina-ai`) | 10 次 |
| Aov (`aov-cc`) | 11 次 |
| Opencv (`opencv-org`) | 11 次 |
| Xget (`xget-xi-xu-me`) | 11 次 |
| 53kf (`53kf-com`) | 11 次 |
| Agent (`agent-xfyun-cn`) | 11 次 |
| Agents (`agents-baidu-com`) | 11 次 |
| Aidaxue (`aidaxue-com`) | 11 次 |
| Aigc (`aigc-baidu-com`) | 11 次 |
| Betteryeah (`betteryeah-com`) | 21 次 |
| Biaodaren (`biaodaren-manaont-com`) | 11 次 |
| Boomy (`boomy-com`) | 11 次 |
| Chanjing (`chanjing-cc`) | 11 次 |
| Chat (`chat-openai-com`) | 11 次 |
| Chatglm (`chatglm-cn`) | 11 次 |
| Claid (`claid-ai`) | 11 次 |
| Class (`class-hujiang-com`) | 11 次 |
| Danjuanapp (`danjuanapp-com`) | 11 次 |
| Data (`data-xiguaji-com`) | 11 次 |
| Designer (`designer-microsoft-com`) | 11 次 |
| Dezgo (`dezgo-com`) | 11 次 |
| Digen (`digen-ai`) | 11 次 |
| Docmee (`docmee-cn`) | 11 次 |
| Douchacha (`douchacha-com`) | 11 次 |
| Eudic (`eudic-net`) | 13 次 |
| Fanyi (`fanyi-xfyun-cn`) | 11 次 |
| Fanyi (`fanyi-youdao-com`) | 11 次 |
| Flowus (`flowus-cn`) | 11 次 |
| Genmo (`genmo-ai`) | 20 次 |
| Hiecho (`hiecho-youdao-com`) | 11 次 |
| Icourse163 (`icourse163-org`) | 11 次 |
| Koyfin (`koyfin-com`) | 11 次 |
| Langgpt (`langgpt-ai`) | 11 次 |
| Maas (`maas-xfyun-cn`) | 11 次 |
| Miocai (`miocai-com`) | 11 次 |
| Mixo (`mixo-io`) | 20 次 |
| N (`n-cn`) | 11 次 |
| One (`one-alimama-com`) | 11 次 |
| Pdf365 (`pdf365-cn`) | 11 次 |
| Polyv (`polyv-net`) | 11 次 |
| Ppt (`ppt-101-com`) | 11 次 |
| Publer (`publer-com`) | 11 次 |
| Qian-gua (`qian-gua-com`) | 11 次 |
| Reamaze (`reamaze-com`) | 11 次 |
| Seekout (`seekout-com`) | 11 次 |
| Sinoclick (`sinoclick-com`) | 11 次 |
| Stepfun (`stepfun-com`) | 11 次 |
| Tools (`tools-pdf24-org`) | 11 次 |
| Tubebuddy (`tubebuddy-com`) | 11 次 |
| Web (`web-baimiaoapp-com`) | 11 次 |
| Wrd (`wrd-cn`) | 11 次 |
| Wxb (`wxb-com`) | 11 次 |
| Xd (`xd-newrank-cn`) | 11 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 11 次 |
| Xiaoi (`xiaoi-com`) | 11 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 11 次 |
| Yuanqi (`yuanqi-tencent-com`) | 11 次 |
| Yunzhiai (`yunzhiai-cn`) | 12 次 |
| Zh (`zh-d2l-ai`) | 22 次 |
| Zhaopin (`zhaopin-com`) | 11 次 |
| Zhibojiajia (`zhibojiajia-com`) | 11 次 |
| Zj (`zj-xfyun-cn`) | 11 次 |
| Zhipin (`zhipin-com`) | 11 次 |
| Panjaya (`panjaya-ai`) | 11 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 1 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 1 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 1 次 |
| Apifile (`apifile-woozooo-com`) | 19 次 |
| Zlib (`zlib-net`) | 11 次 |
| Doxygen (`doxygen-nl`) | 11 次 |
| Ai-solutions (`ai-solutions-com`) | 11 次 |
| Allatori (`allatori-com`) | 11 次 |
| Dbvis (`dbvis-com`) | 11 次 |
| Exceljava (`exceljava-com`) | 11 次 |
| Itemanalysis (`itemanalysis-com`) | 11 次 |
| Knopflerfish (`knopflerfish-org`) | 11 次 |
| Randelshofer (`randelshofer-ch`) | 11 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 11 次 |
| Singularsys (`singularsys-com`) | 11 次 |
| Voltactivedata (`voltactivedata-com`) | 11 次 |
| Bito (`bito-ai`) | 11 次 |
| Git (`git-blob42-xyz`) | 11 次 |
| Langfuse (`langfuse-com`) | 11 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 11 次 |
| Gofile (`gofile-io`) | 11 次 |
| Paperscope (`paperscope-ai`) | 11 次 |
| Higson (`higson-io`) | 11 次 |
| Quantnet (`quantnet-com`) | 13 次 |
| Privacy (`privacy-qq-com`) | 11 次 |
| Benlester (`benlester-me`) | 11 次 |
| Github-proxy (`github-proxy-com`) | 11 次 |
| Preemptive (`preemptive-com`) | 11 次 |
| Travis-ci (`travis-ci-com`) | 11 次 |
| Gowinston (`gowinston-ai`) | 11 次 |
| Img (`img-yourdomain-com`) | 11 次 |
| Sora (`sora-chatgpt-com`) | 14 次 |
| Nvaccess (`nvaccess-org`) | 11 次 |
| Zhida (`zhida-zhihu-com`) | 11 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 230 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **237** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（4970 个）。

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
优先按它拼；只有 `url_template_policy` 标为默认形态的节点才能套 `contract`。几条硬规则：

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
