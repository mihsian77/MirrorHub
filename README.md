# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 📊 数据自动更新于 **2026-11-30T08:35:09Z**，每 6 小时刷新一次。当前 ✅ **86** 通过校验 / ⚠️ **167** 不稳定 / ⚰️ **889** 已失效归档。

## 核心特性

- **254 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 66ms | V6 | 5.25 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 66ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 3 | 79ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 4 | 93ms | Git | 4.79 MB/s | `https://git.820828.xyz` | 通用代理 |
| 5 | 94ms | Github | 3.33 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 6 | 102ms | Gh | 3.86 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 7 | 102ms | Git | 4.33 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 8 | 102ms | Github | 3.59 MB/s | `https://github.788787.xyz` | 通用代理 |
| 9 | 106ms | Gh | 3.09 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 10 | 109ms | Gp | 4.27 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 11 | 111ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 12 | 112ms | Gh | 3.09 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 13 | 113ms | Github | 3.92 MB/s | `https://github.880824.xyz` | 通用代理 |
| 14 | 115ms | Github | 3.84 MB/s | `https://github.ihnic.com` | 通用代理 |
| 15 | 118ms | Ghp | 3.99 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 16 | 118ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 17 | 120ms | Hub | 3.24 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 18 | 122ms | Proxy | 3.61 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 19 | 123ms | GH-Proxy | 3.19 MB/s | `https://gh-proxy.com` | 通用代理 |
| 20 | 128ms | Ghproxy | 4.47 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 21 | 132ms | Github | 4.07 MB/s | `https://github.boringhex.top` | 通用代理 |
| 22 | 146ms | GH Monlor | 2.25 MB/s | `https://gh.monlor.com` | 通用代理 |
| 23 | 146ms | Tvv | 4.52 MB/s | `https://tvv.tw` | 通用代理 |
| 24 | 147ms | Gh | 2.66 MB/s | `https://gh.chjina.com` | 通用代理 |
| 25 | 151ms | GH-Proxy Org | 3.63 MB/s | `https://gh-proxy.org` | 通用代理 |
| 26 | 155ms | Gh | 3.35 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 27 | 168ms | FastGit CC | 3.27 MB/s | `https://fastgit.cc` | 通用代理 |
| 28 | 174ms | Ggg | 4.34 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 29 | 175ms | Kenyu | 3.75 MB/s | `https://kenyu.ggff.net` | 通用代理 |
| 30 | 184ms | CrashMC CDN | 2.91 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 31 | 191ms | Edgeone | 5.33 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 32 | 193ms | Cdn | 4.72 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 33 | 194ms | Gh | 1.4 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 34 | 200ms | Jiashu | 4.6 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 35 | 207ms | Cors | 2.78 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 36 | 216ms | Ghproxy | 0.89 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 37 | 228ms | V4 | 4.47 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 38 | 230ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 39 | 235ms | Ghproxy | 0.97 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 40 | 248ms | Gh | 4.55 MB/s | `https://gh.idayer.com` | 通用代理 |
| 41 | 252ms | GHFast | 0.57 MB/s | `https://ghfast.top` | 通用代理 |
| 42 | 254ms | Edgeone | 3.24 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 43 | 256ms | Cdn | 2.83 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 44 | 266ms | Axisnow | 2.2 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 45 | 281ms | Cfkua | 3.02 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 46 | 282ms | Github | 0.24 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 47 | 287ms | Ghproxy | 1.28 MB/s | `https://ghproxy.vip` | 通用代理 |
| 48 | 290ms | Github | 3.39 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 49 | 294ms | Hk | 2.23 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 50 | 295ms | Github | 3.39 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 51 | 303ms | Getgit | 3.84 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 52 | 324ms | Github | 3.83 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 53 | 328ms | Gh | 0.59 MB/s | `https://gh.noki.icu` | 通用代理 |
| 54 | 340ms | Gh | 0.89 MB/s | `https://gh.padao.fun` | 通用代理 |
| 55 | 342ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 56 | 349ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 57 | 353ms | Github | 3.37 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 58 | 370ms | Gh | 0.74 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 59 | 377ms | Ghproxy | 0.41 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 60 | 425ms | Proxy | 2.53 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 61 | 431ms | YYLX Git | 0.86 MB/s | `https://git.yylx.win` | 通用代理 |
| 62 | 448ms | Hub | 0.27 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 63 | 450ms | GHProxy Net | 0.05 MB/s | `https://ghproxy.net` | 通用代理 |
| 64 | 451ms | V6 | 3.54 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 65 | 585ms | Fastfile | 2.34 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 66 | 587ms | Github | 0.34 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 67 | 606ms | Ednovas Mirror | 0.35 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 68 | 615ms | Gh | 1.23 MB/s | `https://gh.39.al` | 通用代理 |
| 69 | 622ms | Ghm | 2.47 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 70 | 655ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 71 | 718ms | Gh | 0.85 MB/s | `https://gh.dpik.top` | 通用代理 |
| 72 | 727ms | Ghproxy | 0.37 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 73 | 759ms | Git | 0.26 MB/s | `https://git.tangbai.cc` | 通用代理 |
| 74 | 761ms | Gh | 0.13 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 75 | 781ms | Sina | 0.04 MB/s | `https://sina.dev` | 通用代理 |
| 76 | 786ms | GHFile Geekertao | 0.67 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 77 | 918ms | Gitproxy | 0.61 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 78 | 957ms | Ghproxy | 0.98 MB/s | `https://ghproxy.it` | 通用代理 |
| 79 | 1086ms | Git | 0.49 MB/s | `https://git.669966.xyz` | 通用代理 |
| 80 | 1646ms | Web | 0.2 MB/s | `https://web.archive.org` | 通用代理 |
| 81 | 1820ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 82 | 1961ms | Wget | 0.01 MB/s | `https://wget.la` | 通用代理 |
| 83 | 2727ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 84 | 2852ms | G | 0.03 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 85 | 3497ms | GHProxy MonkeyRay | 0.08 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 86 | 6178ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 87 | 6309ms | Proxy | 0.02 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（167 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Github (`github-chenc-dev`) | 23 次 |
| Yourdomain (`yourdomain-com`) | 2 次 |
| Atomgit (`atomgit-com`) | 2 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 2 次 |
| Mimo (`mimo-mi-com`) | 2 次 |
| Terranor (`terranor-no`) | 2 次 |
| Manual (`manual-getsurfboard-com`) | 2 次 |
| Code (`code-leez-tech`) | 6 次 |
| Fastgpt (`fastgpt-leez-tech`) | 5 次 |
| Status (`status-leez-tech`) | 6 次 |
| Ark (`ark-intel-com`) | 8 次 |
| Gitcode (`gitcode-com`) | 2 次 |
| Aistack (`aistack-to`) | 3 次 |
| Ccgather (`ccgather-com`) | 2 次 |
| Clayrune (`clayrune-io`) | 13 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 2 次 |
| Demo (`demo-whodb-com`) | 2 次 |
| Hevolve (`hevolve-ai`) | 2 次 |
| Internhack (`internhack-xyz`) | 2 次 |
| Local-mcp (`local-mcp-com`) | 2 次 |
| Memstack (`memstack-pro`) | 2 次 |
| Os (`os-ryo-lu`) | 2 次 |
| Sprite (`sprite-gorest-ai`) | 2 次 |
| Bks (`bks-indevs-in`) | 2 次 |
| Caiji (`caiji-cyou`) | 2 次 |
| Console (`console-cloud-tencent-com`) | 2 次 |
| Sonarcloud (`sonarcloud-io`) | 2 次 |
| Electronforge (`electronforge-io`) | 2 次 |
| Adult (`adult-contents-fc2-com`) | 2 次 |
| Provider (`provider-com`) | 2 次 |
| Dbgate (`dbgate-org`) | 3 次 |
| Tcl (`tcl-tk`) | 9 次 |
| Console (`console-tencentcloud-com`) | 2 次 |
| Doc (`doc-libsodium-org`) | 2 次 |
| Gh (`gh-ddlc-top`) | 8 次 |
| Github (`github-dpik-top`) | 8 次 |
| Code (`code-usgs-gov`) | 14 次 |
| Cs (`cs-waikato-ac-nz`) | 2 次 |
| Db (`db-jodd-org`) | 2 次 |
| Developer (`developer-jdcloud-com`) | 2 次 |
| Docs (`docs-chartsql-com`) | 2 次 |
| Lagarto (`lagarto-jodd-org`) | 2 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 2 次 |
| Maplesoft (`maplesoft-com`) | 2 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 2 次 |
| Petite (`petite-jodd-org`) | 2 次 |
| Primeton (`primeton-com`) | 2 次 |
| Props (`props-jodd-org`) | 2 次 |
| Proxetta (`proxetta-jodd-org`) | 2 次 |
| Pulse-commerce (`pulse-commerce-com`) | 2 次 |
| Tridium (`tridium-com`) | 3 次 |
| Wiki (`wiki-wocommunity-org`) | 2 次 |
| Chatgpt (`chatgpt-com`) | 2 次 |
| Jwebmp (`jwebmp-com`) | 2 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 2 次 |
| 104 (`104-com-tw`) | 19 次 |
| Ngrok (`ngrok-com`) | 2 次 |
| R (`r-jina-ai`) | 1 次 |
| Aov (`aov-cc`) | 2 次 |
| Opencv (`opencv-org`) | 2 次 |
| Xget (`xget-xi-xu-me`) | 2 次 |
| 51job (`51job-com`) | 2 次 |
| 53kf (`53kf-com`) | 2 次 |
| Agent (`agent-xfyun-cn`) | 2 次 |
| Agents (`agents-baidu-com`) | 2 次 |
| Aidaxue (`aidaxue-com`) | 2 次 |
| Aigc (`aigc-baidu-com`) | 2 次 |
| Betteryeah (`betteryeah-com`) | 12 次 |
| Biaodaren (`biaodaren-manaont-com`) | 2 次 |
| Boomy (`boomy-com`) | 2 次 |
| Chanjing (`chanjing-cc`) | 2 次 |
| Chat (`chat-openai-com`) | 2 次 |
| Chatglm (`chatglm-cn`) | 2 次 |
| Claid (`claid-ai`) | 2 次 |
| Class (`class-hujiang-com`) | 2 次 |
| Classpoint (`classpoint-io`) | 24 次 |
| Danjuanapp (`danjuanapp-com`) | 2 次 |
| Data (`data-xiguaji-com`) | 2 次 |
| Designer (`designer-microsoft-com`) | 2 次 |
| Dezgo (`dezgo-com`) | 2 次 |
| Digen (`digen-ai`) | 2 次 |
| Docmee (`docmee-cn`) | 2 次 |
| Douchacha (`douchacha-com`) | 2 次 |
| Eudic (`eudic-net`) | 4 次 |
| Fanyi (`fanyi-xfyun-cn`) | 2 次 |
| Fanyi (`fanyi-youdao-com`) | 2 次 |
| Flowus (`flowus-cn`) | 2 次 |
| Front (`front-com`) | 11 次 |
| Genmo (`genmo-ai`) | 11 次 |
| Hiecho (`hiecho-youdao-com`) | 2 次 |
| Huitun (`huitun-com`) | 2 次 |
| Icourse163 (`icourse163-org`) | 2 次 |
| Kaipai (`kaipai-com`) | 2 次 |
| Ketangpai (`ketangpai-com`) | 2 次 |
| Koyfin (`koyfin-com`) | 2 次 |
| Langgpt (`langgpt-ai`) | 2 次 |
| Maas (`maas-xfyun-cn`) | 2 次 |
| Miocai (`miocai-com`) | 2 次 |
| Mixo (`mixo-io`) | 11 次 |
| N (`n-cn`) | 2 次 |
| One (`one-alimama-com`) | 2 次 |
| Pdf365 (`pdf365-cn`) | 2 次 |
| Pkulaw (`pkulaw-com`) | 4 次 |
| Polyv (`polyv-net`) | 2 次 |
| Ppt (`ppt-101-com`) | 2 次 |
| Publer (`publer-com`) | 2 次 |
| Qian-gua (`qian-gua-com`) | 2 次 |
| Reamaze (`reamaze-com`) | 2 次 |
| Rork (`rork-com`) | 19 次 |
| Seekout (`seekout-com`) | 2 次 |
| Sinoclick (`sinoclick-com`) | 2 次 |
| Stepfun (`stepfun-com`) | 2 次 |
| Tools (`tools-pdf24-org`) | 2 次 |
| Tubebuddy (`tubebuddy-com`) | 2 次 |
| Web (`web-baimiaoapp-com`) | 2 次 |
| Whee (`whee-com`) | 2 次 |
| Wiley (`wiley-com`) | 2 次 |
| Wrd (`wrd-cn`) | 2 次 |
| Wukong (`wukong-com`) | 3 次 |
| Wxb (`wxb-com`) | 2 次 |
| Xd (`xd-newrank-cn`) | 2 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 2 次 |
| Xiaoi (`xiaoi-com`) | 2 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 2 次 |
| Yuanqi (`yuanqi-tencent-com`) | 2 次 |
| Yunzhiai (`yunzhiai-cn`) | 3 次 |
| Zh (`zh-d2l-ai`) | 13 次 |
| Zhaopin (`zhaopin-com`) | 2 次 |
| Zhibojiajia (`zhibojiajia-com`) | 2 次 |
| Zj (`zj-xfyun-cn`) | 2 次 |
| Zhipin (`zhipin-com`) | 2 次 |
| Panjaya (`panjaya-ai`) | 2 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 8 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 8 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 8 次 |
| Apifile (`apifile-woozooo-com`) | 10 次 |
| Zlib (`zlib-net`) | 2 次 |
| Doxygen (`doxygen-nl`) | 2 次 |
| Ai-solutions (`ai-solutions-com`) | 2 次 |
| Allatori (`allatori-com`) | 2 次 |
| Dbvis (`dbvis-com`) | 2 次 |
| Exceljava (`exceljava-com`) | 2 次 |
| Itemanalysis (`itemanalysis-com`) | 2 次 |
| Knopflerfish (`knopflerfish-org`) | 2 次 |
| Randelshofer (`randelshofer-ch`) | 2 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 2 次 |
| Singularsys (`singularsys-com`) | 2 次 |
| Voltactivedata (`voltactivedata-com`) | 2 次 |
| Bito (`bito-ai`) | 2 次 |
| Git (`git-blob42-xyz`) | 2 次 |
| Langfuse (`langfuse-com`) | 2 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 2 次 |
| Gofile (`gofile-io`) | 2 次 |
| Paperscope (`paperscope-ai`) | 2 次 |
| Higson (`higson-io`) | 2 次 |
| Quantnet (`quantnet-com`) | 4 次 |
| Privacy (`privacy-qq-com`) | 2 次 |
| Benlester (`benlester-me`) | 2 次 |
| Github-proxy (`github-proxy-com`) | 2 次 |
| Preemptive (`preemptive-com`) | 2 次 |
| Travis-ci (`travis-ci-com`) | 2 次 |
| Gowinston (`gowinston-ai`) | 2 次 |
| Img (`img-yourdomain-com`) | 2 次 |
| Sora (`sora-chatgpt-com`) | 5 次 |
| Nvaccess (`nvaccess-org`) | 2 次 |
| Nvda-addons (`nvda-addons-ru`) | 2 次 |
| Zhida (`zhida-zhihu-com`) | 2 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 247 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **254** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（889 个）。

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
