# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址 + 节点状态看板）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-02T06:16:49Z**，每 6 小时刷新一次。当前 ✅ **81** 通过校验 / ⚠️ **158** 不稳定 / ⚰️ **4928** 已失效归档。

## 核心特性

- **240 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 75ms | Cdn | 2.95 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 2 | 79ms | V6 | 3.31 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 3 | 82ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 4 | 90ms | V4 | 3.07 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 5 | 103ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 6 | 114ms | Edgeone | 3.11 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 7 | 117ms | Github | 2.15 MB/s | `https://github.880824.xyz` | 通用代理 |
| 8 | 121ms | Ghp | 2.98 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 9 | 121ms | Github | 2.09 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 10 | 122ms | Git | 2.32 MB/s | `https://git.820828.xyz` | 通用代理 |
| 11 | 126ms | Gh | 2.43 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 12 | 126ms | Github | 2.46 MB/s | `https://github.788787.xyz` | 通用代理 |
| 13 | 128ms | Axisnow | 2.71 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 14 | 129ms | Gh | 2.09 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 15 | 132ms | Edgeone | 1.89 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 16 | 133ms | GH-Proxy | 2.91 MB/s | `https://gh-proxy.com` | 通用代理 |
| 17 | 133ms | Git | 2.35 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 18 | 133ms | Hub | 2.33 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 19 | 133ms | Proxy | 2.51 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 20 | 134ms | Gp | 2.41 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 21 | 135ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 22 | 135ms | Github | 2.42 MB/s | `https://github.ihnic.com` | 通用代理 |
| 23 | 137ms | GH-Proxy Org | 1.87 MB/s | `https://gh-proxy.org` | 通用代理 |
| 24 | 140ms | Cdn | 1.81 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 25 | 140ms | Gh | 2.08 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 26 | 140ms | Tvv | 2.19 MB/s | `https://tvv.tw` | 通用代理 |
| 27 | 142ms | GH Monlor | 2.39 MB/s | `https://gh.monlor.com` | 通用代理 |
| 28 | 143ms | Gh | 2.35 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 29 | 144ms | Ghproxy | 2.06 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 30 | 144ms | Github | 2.11 MB/s | `https://github.boringhex.top` | 通用代理 |
| 31 | 157ms | Ggg | 2.17 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 32 | 160ms | Jiashu | 2.54 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 33 | 162ms | Cors | 2.21 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 34 | 162ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 35 | 167ms | Gh | 1.71 MB/s | `https://gh.chjina.com` | 通用代理 |
| 36 | 170ms | Hk | 1.26 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 37 | 185ms | Github | 2.39 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 38 | 190ms | Ghproxy | 2.2 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 39 | 201ms | FastGit CC | 2.25 MB/s | `https://fastgit.cc` | 通用代理 |
| 40 | 202ms | Github | 2.09 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 41 | 205ms | CrashMC CDN | 1.6 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 42 | 206ms | Github | 2.17 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 43 | 213ms | Gh | 2.3 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 44 | 216ms | Gh | 2.8 MB/s | `https://gh.idayer.com` | 通用代理 |
| 45 | 225ms | Github | 2.14 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 46 | 228ms | V6 | 1.86 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 47 | 229ms | GHFast | 1.59 MB/s | `https://ghfast.top` | 通用代理 |
| 48 | 229ms | Ghproxy | 1.6 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 49 | 229ms | Github | 0.39 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 50 | 238ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 51 | 254ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 52 | 259ms | Proxy | 2.73 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 53 | 276ms | Getgit | 1.37 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 54 | 284ms | Fastfile | 1.47 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 55 | 301ms | Ghproxy | 1.14 MB/s | `https://ghproxy.it` | 通用代理 |
| 56 | 310ms | Gh | 0.55 MB/s | `https://gh.noki.icu` | 通用代理 |
| 57 | 321ms | Cfkua | 1.66 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 58 | 324ms | Gh | 1.13 MB/s | `https://gh.padao.fun` | 通用代理 |
| 59 | 333ms | YYLX Git | 1.17 MB/s | `https://git.yylx.win` | 通用代理 |
| 60 | 350ms | Ghm | 1.4 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 61 | 350ms | Ghproxy | 0.41 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 62 | 381ms | Gh | 0.68 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 63 | 421ms | Gh | 1.57 MB/s | `https://gh.39.al` | 通用代理 |
| 64 | 432ms | Hub | 0.33 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 65 | 454ms | GHProxy Net | 0.02 MB/s | `https://ghproxy.net` | 通用代理 |
| 66 | 464ms | Gh | 0.55 MB/s | `https://gh.dpik.top` | 通用代理 |
| 67 | 608ms | Ednovas Mirror | 1.05 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 68 | 709ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 69 | 722ms | Ghproxy | 0.37 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 70 | 748ms | Gitproxy | 0.23 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 71 | 773ms | Git | 0.4 MB/s | `https://git.669966.xyz` | 通用代理 |
| 72 | 809ms | GHFile Geekertao | 0.47 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 73 | 818ms | Gh | 0.65 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 74 | 852ms | Git | 0.23 MB/s | `https://git.tangbai.cc` | 通用代理 |
| 75 | 902ms | Github | 0.56 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 76 | 1199ms | Wget | 0.15 MB/s | `https://wget.la` | 通用代理 |
| 77 | 1202ms | Web | 0.17 MB/s | `https://web.archive.org` | 通用代理 |
| 78 | 1738ms | G | 0.2 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 79 | 1759ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 80 | 2090ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 81 | 2500ms | GHProxy MonkeyRay | 0.07 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 82 | 6298ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（158 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GitClone (`gitclone-com`) | 1 次 |
| Kenyu (`kenyu-ggff-net`) | 4 次 |
| Yourdomain (`yourdomain-com`) | 8 次 |
| Atomgit (`atomgit-com`) | 8 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 8 次 |
| Proxy (`proxy-vvvv-ee`) | 2 次 |
| Mimo (`mimo-mi-com`) | 8 次 |
| Terranor (`terranor-no`) | 8 次 |
| Manual (`manual-getsurfboard-com`) | 8 次 |
| Code (`code-leez-tech`) | 12 次 |
| Fastgpt (`fastgpt-leez-tech`) | 11 次 |
| Status (`status-leez-tech`) | 12 次 |
| Ark (`ark-intel-com`) | 14 次 |
| Gitcode (`gitcode-com`) | 8 次 |
| Ccgather (`ccgather-com`) | 8 次 |
| Clayrune (`clayrune-io`) | 19 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 8 次 |
| Demo (`demo-whodb-com`) | 8 次 |
| Hevolve (`hevolve-ai`) | 8 次 |
| Internhack (`internhack-xyz`) | 8 次 |
| Local-mcp (`local-mcp-com`) | 8 次 |
| Memstack (`memstack-pro`) | 8 次 |
| Os (`os-ryo-lu`) | 8 次 |
| Sprite (`sprite-gorest-ai`) | 8 次 |
| Bks (`bks-indevs-in`) | 8 次 |
| Caiji (`caiji-cyou`) | 8 次 |
| Console (`console-cloud-tencent-com`) | 8 次 |
| Sonarcloud (`sonarcloud-io`) | 8 次 |
| Electronforge (`electronforge-io`) | 8 次 |
| Adult (`adult-contents-fc2-com`) | 8 次 |
| Sina (`sina-dev`) | 6 次 |
| Provider (`provider-com`) | 8 次 |
| Tcl (`tcl-tk`) | 15 次 |
| Console (`console-tencentcloud-com`) | 8 次 |
| Doc (`doc-libsodium-org`) | 8 次 |
| Gh (`gh-ddlc-top`) | 1 次 |
| Github (`github-dpik-top`) | 4 次 |
| Ghproxy (`ghproxy-vip`) | 1 次 |
| Code (`code-usgs-gov`) | 20 次 |
| Cs (`cs-waikato-ac-nz`) | 8 次 |
| Db (`db-jodd-org`) | 8 次 |
| Developer (`developer-jdcloud-com`) | 8 次 |
| Docs (`docs-chartsql-com`) | 8 次 |
| Lagarto (`lagarto-jodd-org`) | 8 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 8 次 |
| Maplesoft (`maplesoft-com`) | 8 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 8 次 |
| Petite (`petite-jodd-org`) | 8 次 |
| Primeton (`primeton-com`) | 8 次 |
| Props (`props-jodd-org`) | 8 次 |
| Proxetta (`proxetta-jodd-org`) | 8 次 |
| Pulse-commerce (`pulse-commerce-com`) | 8 次 |
| Wiki (`wiki-wocommunity-org`) | 8 次 |
| Chatgpt (`chatgpt-com`) | 8 次 |
| Jwebmp (`jwebmp-com`) | 8 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 8 次 |
| 104 (`104-com-tw`) | 25 次 |
| Ngrok (`ngrok-com`) | 8 次 |
| R (`r-jina-ai`) | 7 次 |
| Aov (`aov-cc`) | 8 次 |
| Opencv (`opencv-org`) | 8 次 |
| Xget (`xget-xi-xu-me`) | 8 次 |
| 53kf (`53kf-com`) | 8 次 |
| Agent (`agent-xfyun-cn`) | 8 次 |
| Agents (`agents-baidu-com`) | 8 次 |
| Aidaxue (`aidaxue-com`) | 8 次 |
| Aigc (`aigc-baidu-com`) | 8 次 |
| Betteryeah (`betteryeah-com`) | 18 次 |
| Biaodaren (`biaodaren-manaont-com`) | 8 次 |
| Boomy (`boomy-com`) | 8 次 |
| Chanjing (`chanjing-cc`) | 8 次 |
| Chat (`chat-openai-com`) | 8 次 |
| Chatglm (`chatglm-cn`) | 8 次 |
| Claid (`claid-ai`) | 8 次 |
| Class (`class-hujiang-com`) | 8 次 |
| Danjuanapp (`danjuanapp-com`) | 8 次 |
| Data (`data-xiguaji-com`) | 8 次 |
| Designer (`designer-microsoft-com`) | 8 次 |
| Dezgo (`dezgo-com`) | 8 次 |
| Digen (`digen-ai`) | 8 次 |
| Docmee (`docmee-cn`) | 8 次 |
| Douchacha (`douchacha-com`) | 8 次 |
| Eudic (`eudic-net`) | 10 次 |
| Fanyi (`fanyi-xfyun-cn`) | 8 次 |
| Fanyi (`fanyi-youdao-com`) | 8 次 |
| Flowus (`flowus-cn`) | 8 次 |
| Front (`front-com`) | 17 次 |
| Genmo (`genmo-ai`) | 17 次 |
| Hiecho (`hiecho-youdao-com`) | 8 次 |
| Icourse163 (`icourse163-org`) | 8 次 |
| Koyfin (`koyfin-com`) | 8 次 |
| Langgpt (`langgpt-ai`) | 8 次 |
| Maas (`maas-xfyun-cn`) | 8 次 |
| Miocai (`miocai-com`) | 8 次 |
| Mixo (`mixo-io`) | 17 次 |
| N (`n-cn`) | 8 次 |
| One (`one-alimama-com`) | 8 次 |
| Pdf365 (`pdf365-cn`) | 8 次 |
| Polyv (`polyv-net`) | 8 次 |
| Ppt (`ppt-101-com`) | 8 次 |
| Publer (`publer-com`) | 8 次 |
| Qian-gua (`qian-gua-com`) | 8 次 |
| Reamaze (`reamaze-com`) | 8 次 |
| Rork (`rork-com`) | 25 次 |
| Seekout (`seekout-com`) | 8 次 |
| Sinoclick (`sinoclick-com`) | 8 次 |
| Stepfun (`stepfun-com`) | 8 次 |
| Tools (`tools-pdf24-org`) | 8 次 |
| Tubebuddy (`tubebuddy-com`) | 8 次 |
| Web (`web-baimiaoapp-com`) | 8 次 |
| Wrd (`wrd-cn`) | 8 次 |
| Wxb (`wxb-com`) | 8 次 |
| Xd (`xd-newrank-cn`) | 8 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 8 次 |
| Xiaoi (`xiaoi-com`) | 8 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 8 次 |
| Yuanqi (`yuanqi-tencent-com`) | 8 次 |
| Yunzhiai (`yunzhiai-cn`) | 9 次 |
| Zh (`zh-d2l-ai`) | 19 次 |
| Zhaopin (`zhaopin-com`) | 8 次 |
| Zhibojiajia (`zhibojiajia-com`) | 8 次 |
| Zj (`zj-xfyun-cn`) | 8 次 |
| Zhipin (`zhipin-com`) | 8 次 |
| Panjaya (`panjaya-ai`) | 8 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 1 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 3 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 3 次 |
| Apifile (`apifile-woozooo-com`) | 16 次 |
| Zlib (`zlib-net`) | 8 次 |
| Doxygen (`doxygen-nl`) | 8 次 |
| Ai-solutions (`ai-solutions-com`) | 8 次 |
| Allatori (`allatori-com`) | 8 次 |
| Dbvis (`dbvis-com`) | 8 次 |
| Exceljava (`exceljava-com`) | 8 次 |
| Itemanalysis (`itemanalysis-com`) | 8 次 |
| Knopflerfish (`knopflerfish-org`) | 8 次 |
| Randelshofer (`randelshofer-ch`) | 8 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 8 次 |
| Singularsys (`singularsys-com`) | 8 次 |
| Voltactivedata (`voltactivedata-com`) | 8 次 |
| Bito (`bito-ai`) | 8 次 |
| Git (`git-blob42-xyz`) | 8 次 |
| Langfuse (`langfuse-com`) | 8 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 8 次 |
| Gofile (`gofile-io`) | 8 次 |
| Paperscope (`paperscope-ai`) | 8 次 |
| Higson (`higson-io`) | 8 次 |
| Quantnet (`quantnet-com`) | 10 次 |
| Privacy (`privacy-qq-com`) | 8 次 |
| Benlester (`benlester-me`) | 8 次 |
| Github-proxy (`github-proxy-com`) | 8 次 |
| Preemptive (`preemptive-com`) | 8 次 |
| Travis-ci (`travis-ci-com`) | 8 次 |
| Gowinston (`gowinston-ai`) | 8 次 |
| Img (`img-yourdomain-com`) | 8 次 |
| Sora (`sora-chatgpt-com`) | 11 次 |
| Nvaccess (`nvaccess-org`) | 8 次 |
| Zhida (`zhida-zhihu-com`) | 8 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 233 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **240** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（4928 个）。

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

`mirrors.json` 里的 `contract` 字段就是这几种形态的模板，直接照着拼。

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
