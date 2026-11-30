# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址 + 节点状态看板）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-11-30T11:08:39Z**，每 6 小时刷新一次。当前 ✅ **82** 通过校验 / ⚠️ **169** 不稳定 / ⚰️ **891** 已失效归档。

## 核心特性

- **252 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 66ms | V6 | 4.3 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 70ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 3 | 78ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 4 | 92ms | Git | 4.05 MB/s | `https://git.820828.xyz` | 通用代理 |
| 5 | 96ms | Github | 4.0 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 6 | 104ms | Gh | 3.85 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 7 | 104ms | Github | 4.49 MB/s | `https://github.788787.xyz` | 通用代理 |
| 8 | 105ms | Gp | 3.75 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 9 | 106ms | Git | 3.98 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 10 | 107ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 11 | 108ms | Gh | 3.72 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 12 | 111ms | Gh | 4.09 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 13 | 113ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 14 | 113ms | Github | 4.26 MB/s | `https://github.880824.xyz` | 通用代理 |
| 15 | 114ms | Github | 3.83 MB/s | `https://github.ihnic.com` | 通用代理 |
| 16 | 114ms | Proxy | 4.12 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 17 | 116ms | Ghp | 4.22 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 18 | 116ms | Hub | 3.54 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 19 | 126ms | Ghproxy | 4.19 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 20 | 131ms | GH-Proxy | 2.4 MB/s | `https://gh-proxy.com` | 通用代理 |
| 21 | 131ms | Github | 3.73 MB/s | `https://github.boringhex.top` | 通用代理 |
| 22 | 140ms | Gh | 4.35 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 23 | 141ms | Tvv | 3.4 MB/s | `https://tvv.tw` | 通用代理 |
| 24 | 142ms | GH Monlor | 1.46 MB/s | `https://gh.monlor.com` | 通用代理 |
| 25 | 146ms | Gh | 2.58 MB/s | `https://gh.chjina.com` | 通用代理 |
| 26 | 159ms | GH-Proxy Org | 2.38 MB/s | `https://gh-proxy.org` | 通用代理 |
| 27 | 162ms | Ggg | 4.09 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 28 | 172ms | Cdn | 4.4 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 29 | 172ms | Kenyu | 4.31 MB/s | `https://kenyu.ggff.net` | 通用代理 |
| 30 | 174ms | FastGit CC | 2.68 MB/s | `https://fastgit.cc` | 通用代理 |
| 31 | 182ms | CrashMC CDN | 1.43 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 32 | 189ms | Jiashu | 3.45 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 33 | 191ms | Edgeone | 4.71 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 34 | 193ms | Cors | 2.69 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 35 | 202ms | Gh | 2.27 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 36 | 202ms | V4 | 4.43 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 37 | 202ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 38 | 212ms | Ghproxy | 1.27 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 39 | 235ms | Github | 3.84 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 40 | 236ms | Cdn | 3.08 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 41 | 240ms | Axisnow | 3.84 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 42 | 241ms | Edgeone | 2.9 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 43 | 242ms | Ghproxy | 1.11 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 44 | 249ms | Github | 4.74 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 45 | 264ms | GHFast | 1.19 MB/s | `https://ghfast.top` | 通用代理 |
| 46 | 268ms | Cfkua | 3.03 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 47 | 268ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 48 | 273ms | Github | 0.73 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 49 | 276ms | Hk | 3.06 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 50 | 289ms | Ghproxy | 1.75 MB/s | `https://ghproxy.vip` | 通用代理 |
| 51 | 294ms | Getgit | 1.92 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 52 | 297ms | Github | 3.54 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 53 | 317ms | Gh | 0.82 MB/s | `https://gh.noki.icu` | 通用代理 |
| 54 | 323ms | Github | 3.94 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 55 | 335ms | Gh | 1.41 MB/s | `https://gh.padao.fun` | 通用代理 |
| 56 | 354ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 57 | 374ms | Gh | 0.66 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 58 | 378ms | Ghproxy | 0.51 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 59 | 379ms | Proxy | 2.4 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 60 | 402ms | YYLX Git | 0.43 MB/s | `https://git.yylx.win` | 通用代理 |
| 61 | 412ms | V6 | 2.92 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 62 | 442ms | Hub | 0.27 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 63 | 526ms | Fastfile | 2.6 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 64 | 572ms | Github | 0.41 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 65 | 575ms | Gh | 0.6 MB/s | `https://gh.39.al` | 通用代理 |
| 66 | 586ms | Ghm | 1.83 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 67 | 675ms | Gh | 0.19 MB/s | `https://gh.dpik.top` | 通用代理 |
| 68 | 679ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 69 | 734ms | Ghproxy | 0.33 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 70 | 801ms | Gh | 0.18 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 71 | 835ms | GHFile Geekertao | 0.51 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 72 | 841ms | Git | - | `https://git.tangbai.cc` | 通用代理 |
| 73 | 894ms | Gitproxy | 0.82 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 74 | 944ms | Ghproxy | 1.06 MB/s | `https://ghproxy.it` | 通用代理 |
| 75 | 1057ms | Git | 0.42 MB/s | `https://git.669966.xyz` | 通用代理 |
| 76 | 1648ms | Web | 0.22 MB/s | `https://web.archive.org` | 通用代理 |
| 77 | 1938ms | Wget | 0.04 MB/s | `https://wget.la` | 通用代理 |
| 78 | 2043ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 79 | 2503ms | G | 0.3 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 80 | 2724ms | GH Nxnow | 0.07 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 81 | 3237ms | GHProxy MonkeyRay | 0.33 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 82 | 4315ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 83 | 6162ms | Proxy | 0.02 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（169 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GHProxy Net (`ghproxy-net`) | 1 次 |
| Ednovas Mirror (`github-ednovas-xyz`) | 1 次 |
| Gh (`gh-idayer-com`) | 1 次 |
| Github (`github-chenc-dev`) | 24 次 |
| Yourdomain (`yourdomain-com`) | 3 次 |
| Atomgit (`atomgit-com`) | 3 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 3 次 |
| Mimo (`mimo-mi-com`) | 3 次 |
| Terranor (`terranor-no`) | 3 次 |
| Manual (`manual-getsurfboard-com`) | 3 次 |
| Code (`code-leez-tech`) | 7 次 |
| Fastgpt (`fastgpt-leez-tech`) | 6 次 |
| Status (`status-leez-tech`) | 7 次 |
| Ark (`ark-intel-com`) | 9 次 |
| Gitcode (`gitcode-com`) | 3 次 |
| Aistack (`aistack-to`) | 4 次 |
| Ccgather (`ccgather-com`) | 3 次 |
| Clayrune (`clayrune-io`) | 14 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 3 次 |
| Demo (`demo-whodb-com`) | 3 次 |
| Hevolve (`hevolve-ai`) | 3 次 |
| Internhack (`internhack-xyz`) | 3 次 |
| Local-mcp (`local-mcp-com`) | 3 次 |
| Memstack (`memstack-pro`) | 3 次 |
| Os (`os-ryo-lu`) | 3 次 |
| Sprite (`sprite-gorest-ai`) | 3 次 |
| Bks (`bks-indevs-in`) | 3 次 |
| Caiji (`caiji-cyou`) | 3 次 |
| Console (`console-cloud-tencent-com`) | 3 次 |
| Sonarcloud (`sonarcloud-io`) | 3 次 |
| Electronforge (`electronforge-io`) | 3 次 |
| Adult (`adult-contents-fc2-com`) | 3 次 |
| Sina (`sina-dev`) | 1 次 |
| Provider (`provider-com`) | 3 次 |
| Dbgate (`dbgate-org`) | 4 次 |
| Tcl (`tcl-tk`) | 10 次 |
| Console (`console-tencentcloud-com`) | 3 次 |
| Doc (`doc-libsodium-org`) | 3 次 |
| Gh (`gh-ddlc-top`) | 9 次 |
| Github (`github-dpik-top`) | 9 次 |
| Code (`code-usgs-gov`) | 15 次 |
| Cs (`cs-waikato-ac-nz`) | 3 次 |
| Db (`db-jodd-org`) | 3 次 |
| Developer (`developer-jdcloud-com`) | 3 次 |
| Docs (`docs-chartsql-com`) | 3 次 |
| Lagarto (`lagarto-jodd-org`) | 3 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 3 次 |
| Maplesoft (`maplesoft-com`) | 3 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 3 次 |
| Petite (`petite-jodd-org`) | 3 次 |
| Primeton (`primeton-com`) | 3 次 |
| Props (`props-jodd-org`) | 3 次 |
| Proxetta (`proxetta-jodd-org`) | 3 次 |
| Pulse-commerce (`pulse-commerce-com`) | 3 次 |
| Tridium (`tridium-com`) | 4 次 |
| Wiki (`wiki-wocommunity-org`) | 3 次 |
| Chatgpt (`chatgpt-com`) | 3 次 |
| Jwebmp (`jwebmp-com`) | 3 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 3 次 |
| 104 (`104-com-tw`) | 20 次 |
| Ngrok (`ngrok-com`) | 3 次 |
| R (`r-jina-ai`) | 2 次 |
| Aov (`aov-cc`) | 3 次 |
| Opencv (`opencv-org`) | 3 次 |
| Xget (`xget-xi-xu-me`) | 3 次 |
| 51job (`51job-com`) | 3 次 |
| 53kf (`53kf-com`) | 3 次 |
| Agent (`agent-xfyun-cn`) | 3 次 |
| Agents (`agents-baidu-com`) | 3 次 |
| Aidaxue (`aidaxue-com`) | 3 次 |
| Aigc (`aigc-baidu-com`) | 3 次 |
| Betteryeah (`betteryeah-com`) | 13 次 |
| Biaodaren (`biaodaren-manaont-com`) | 3 次 |
| Boomy (`boomy-com`) | 3 次 |
| Chanjing (`chanjing-cc`) | 3 次 |
| Chat (`chat-openai-com`) | 3 次 |
| Chatglm (`chatglm-cn`) | 3 次 |
| Claid (`claid-ai`) | 3 次 |
| Class (`class-hujiang-com`) | 3 次 |
| Classpoint (`classpoint-io`) | 25 次 |
| Danjuanapp (`danjuanapp-com`) | 3 次 |
| Data (`data-xiguaji-com`) | 3 次 |
| Designer (`designer-microsoft-com`) | 3 次 |
| Dezgo (`dezgo-com`) | 3 次 |
| Digen (`digen-ai`) | 3 次 |
| Docmee (`docmee-cn`) | 3 次 |
| Douchacha (`douchacha-com`) | 3 次 |
| Eudic (`eudic-net`) | 5 次 |
| Fanyi (`fanyi-xfyun-cn`) | 3 次 |
| Fanyi (`fanyi-youdao-com`) | 3 次 |
| Flowus (`flowus-cn`) | 3 次 |
| Front (`front-com`) | 12 次 |
| Genmo (`genmo-ai`) | 12 次 |
| Hiecho (`hiecho-youdao-com`) | 3 次 |
| Icourse163 (`icourse163-org`) | 3 次 |
| Kaipai (`kaipai-com`) | 3 次 |
| Koyfin (`koyfin-com`) | 3 次 |
| Langgpt (`langgpt-ai`) | 3 次 |
| Maas (`maas-xfyun-cn`) | 3 次 |
| Miocai (`miocai-com`) | 3 次 |
| Mixo (`mixo-io`) | 12 次 |
| N (`n-cn`) | 3 次 |
| One (`one-alimama-com`) | 3 次 |
| Pdf365 (`pdf365-cn`) | 3 次 |
| Pkulaw (`pkulaw-com`) | 5 次 |
| Polyv (`polyv-net`) | 3 次 |
| Ppt (`ppt-101-com`) | 3 次 |
| Publer (`publer-com`) | 3 次 |
| Qian-gua (`qian-gua-com`) | 3 次 |
| Reamaze (`reamaze-com`) | 3 次 |
| Rork (`rork-com`) | 20 次 |
| Seekout (`seekout-com`) | 3 次 |
| Sinoclick (`sinoclick-com`) | 3 次 |
| Stepfun (`stepfun-com`) | 3 次 |
| Tools (`tools-pdf24-org`) | 3 次 |
| Tubebuddy (`tubebuddy-com`) | 3 次 |
| Web (`web-baimiaoapp-com`) | 3 次 |
| Whee (`whee-com`) | 3 次 |
| Wiley (`wiley-com`) | 3 次 |
| Wrd (`wrd-cn`) | 3 次 |
| Wukong (`wukong-com`) | 4 次 |
| Wxb (`wxb-com`) | 3 次 |
| Xd (`xd-newrank-cn`) | 3 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 3 次 |
| Xiaoi (`xiaoi-com`) | 3 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 3 次 |
| Yuanqi (`yuanqi-tencent-com`) | 3 次 |
| Yunzhiai (`yunzhiai-cn`) | 4 次 |
| Zh (`zh-d2l-ai`) | 14 次 |
| Zhaopin (`zhaopin-com`) | 3 次 |
| Zhibojiajia (`zhibojiajia-com`) | 3 次 |
| Zj (`zj-xfyun-cn`) | 3 次 |
| Zhipin (`zhipin-com`) | 3 次 |
| Panjaya (`panjaya-ai`) | 3 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 9 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 9 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 9 次 |
| Apifile (`apifile-woozooo-com`) | 11 次 |
| Zlib (`zlib-net`) | 3 次 |
| Doxygen (`doxygen-nl`) | 3 次 |
| Ai-solutions (`ai-solutions-com`) | 3 次 |
| Allatori (`allatori-com`) | 3 次 |
| Dbvis (`dbvis-com`) | 3 次 |
| Exceljava (`exceljava-com`) | 3 次 |
| Itemanalysis (`itemanalysis-com`) | 3 次 |
| Knopflerfish (`knopflerfish-org`) | 3 次 |
| Randelshofer (`randelshofer-ch`) | 3 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 3 次 |
| Singularsys (`singularsys-com`) | 3 次 |
| Voltactivedata (`voltactivedata-com`) | 3 次 |
| Bito (`bito-ai`) | 3 次 |
| Git (`git-blob42-xyz`) | 3 次 |
| Langfuse (`langfuse-com`) | 3 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 3 次 |
| Gofile (`gofile-io`) | 3 次 |
| Paperscope (`paperscope-ai`) | 3 次 |
| Higson (`higson-io`) | 3 次 |
| Quantnet (`quantnet-com`) | 5 次 |
| Privacy (`privacy-qq-com`) | 3 次 |
| Benlester (`benlester-me`) | 3 次 |
| Github-proxy (`github-proxy-com`) | 3 次 |
| Preemptive (`preemptive-com`) | 3 次 |
| Travis-ci (`travis-ci-com`) | 3 次 |
| Gowinston (`gowinston-ai`) | 3 次 |
| Img (`img-yourdomain-com`) | 3 次 |
| Sora (`sora-chatgpt-com`) | 6 次 |
| Nvaccess (`nvaccess-org`) | 3 次 |
| Nvda-addons (`nvda-addons-ru`) | 3 次 |
| Zhida (`zhida-zhihu-com`) | 3 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 245 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **252** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（891 个）。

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
