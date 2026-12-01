# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址 + 节点状态看板）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-01T01:20:35Z**，每 6 小时刷新一次。当前 ✅ **90** 通过校验 / ⚠️ **153** 不稳定 / ⚰️ **899** 已失效归档。

## 核心特性

- **244 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 66ms | V6 | 3.0 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 76ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 3 | 92ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 4 | 95ms | Git | 2.28 MB/s | `https://git.820828.xyz` | 通用代理 |
| 5 | 100ms | Github | 1.64 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 6 | 103ms | Gh | 2.39 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 7 | 107ms | Gh | 2.01 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 8 | 107ms | Github | 1.86 MB/s | `https://github.788787.xyz` | 通用代理 |
| 9 | 107ms | Gp | 2.6 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 10 | 108ms | Git | 2.19 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 11 | 113ms | Gh | 1.8 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 12 | 113ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 13 | 116ms | Proxy | 2.11 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 14 | 118ms | Ghp | 2.26 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 15 | 118ms | Github | 1.75 MB/s | `https://github.880824.xyz` | 通用代理 |
| 16 | 118ms | Hub | 2.78 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 17 | 121ms | Github | 2.51 MB/s | `https://github.ihnic.com` | 通用代理 |
| 18 | 122ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 19 | 130ms | Github | 2.35 MB/s | `https://github.boringhex.top` | 通用代理 |
| 20 | 131ms | Ghproxy | 1.53 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 21 | 135ms | GH-Proxy | 1.48 MB/s | `https://gh-proxy.com` | 通用代理 |
| 22 | 142ms | Tvv | 2.42 MB/s | `https://tvv.tw` | 通用代理 |
| 23 | 144ms | Gh | 1.91 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 24 | 145ms | GH Monlor | 1.95 MB/s | `https://gh.monlor.com` | 通用代理 |
| 25 | 150ms | Cdn | 3.21 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 26 | 150ms | Gh | 0.81 MB/s | `https://gh.chjina.com` | 通用代理 |
| 27 | 156ms | Ghproxy | 2.59 MB/s | `https://ghproxy.cxkpro.top` | 通用代理 |
| 28 | 162ms | Ggg | 1.97 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 29 | 166ms | GH-Proxy Org | 1.5 MB/s | `https://gh-proxy.org` | 通用代理 |
| 30 | 170ms | FastGit CC | 1.82 MB/s | `https://fastgit.cc` | 通用代理 |
| 31 | 170ms | Kenyu | 2.32 MB/s | `https://kenyu.ggff.net` | 通用代理 |
| 32 | 181ms | Edgeone | 3.18 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 33 | 185ms | CrashMC CDN | 1.41 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 34 | 190ms | V4 | 2.1 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 35 | 194ms | Jiashu | 2.31 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 36 | 196ms | Cors | 1.79 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 37 | 197ms | Gh | 2.68 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 38 | 198ms | Ghproxy | 1.86 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 39 | 211ms | Github | 2.33 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 40 | 219ms | Edgeone | 1.23 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 41 | 219ms | Gitproxy | 2.37 MB/s | `https://gitproxy.mrhjx.cn` | 通用代理 |
| 42 | 222ms | Axisnow | 2.61 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 43 | 224ms | Cdn | 1.85 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 44 | 230ms | Ghproxy | 2.1 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 45 | 232ms | Github | 1.97 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 46 | 232ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 47 | 247ms | Gh | 2.34 MB/s | `https://gh.idayer.com` | 通用代理 |
| 48 | 257ms | GHFast | 1.95 MB/s | `https://ghfast.top` | 通用代理 |
| 49 | 259ms | Hk | 1.46 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 50 | 264ms | Github | 0.4 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 51 | 265ms | Cfkua | 1.12 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 52 | 276ms | Github | 2.29 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 53 | 281ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 54 | 282ms | Ghproxy | 0.94 MB/s | `https://ghproxy.vip` | 通用代理 |
| 55 | 286ms | Github-proxy | 0.62 MB/s | `https://github-proxy.memory-echoes.cn` | 通用代理 |
| 56 | 291ms | Getgit | 2.23 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 57 | 312ms | Gh | 0.59 MB/s | `https://gh.noki.icu` | 通用代理 |
| 58 | 327ms | Github | 2.27 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 59 | 337ms | Gh | 1.01 MB/s | `https://gh.padao.fun` | 通用代理 |
| 60 | 340ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 61 | 342ms | Github | 1.08 MB/s | `https://github.dpik.top` | 通用代理 |
| 62 | 345ms | Fastfile | 1.01 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 63 | 345ms | Proxy | 2.14 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 64 | 372ms | Gh | 0.64 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 65 | 383ms | Ghproxy | 0.38 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 66 | 384ms | YYLX Git | 0.69 MB/s | `https://git.yylx.win` | 通用代理 |
| 67 | 422ms | Gh | 0.46 MB/s | `https://gh.ddlc.top` | 通用代理 |
| 68 | 422ms | V6 | 1.39 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 69 | 432ms | Hub | 0.33 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 70 | 457ms | GHProxy Net | 0.02 MB/s | `https://ghproxy.net` | 通用代理 |
| 71 | 537ms | Gh | 1.25 MB/s | `https://gh.39.al` | 通用代理 |
| 72 | 578ms | Ghm | 1.73 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 73 | 597ms | Ednovas Mirror | 1.27 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 74 | 601ms | Github | 0.22 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 75 | 657ms | Gh | 0.58 MB/s | `https://gh.dpik.top` | 通用代理 |
| 76 | 678ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 77 | 718ms | Ghproxy | 0.35 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 78 | 805ms | GHFile Geekertao | 0.27 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 79 | 840ms | Git | 0.34 MB/s | `https://git.tangbai.cc` | 通用代理 |
| 80 | 847ms | Gitproxy | 0.47 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 81 | 859ms | Gh | 0.24 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 82 | 929ms | Ghproxy | 1.51 MB/s | `https://ghproxy.it` | 通用代理 |
| 83 | 1066ms | Git | 0.33 MB/s | `https://git.669966.xyz` | 通用代理 |
| 84 | 1556ms | Web | 0.1 MB/s | `https://web.archive.org` | 通用代理 |
| 85 | 1976ms | Wget | 0.19 MB/s | `https://wget.la` | 通用代理 |
| 86 | 2015ms | G | 0.24 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 87 | 2238ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 88 | 2717ms | GH Nxnow | 0.02 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 89 | 3128ms | GHProxy MonkeyRay | 0.06 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 90 | 3522ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 91 | 6554ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（153 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Github (`github-chenc-dev`) | 25 次 |
| Yourdomain (`yourdomain-com`) | 4 次 |
| Atomgit (`atomgit-com`) | 4 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 4 次 |
| Mimo (`mimo-mi-com`) | 4 次 |
| Terranor (`terranor-no`) | 4 次 |
| Manual (`manual-getsurfboard-com`) | 4 次 |
| Code (`code-leez-tech`) | 8 次 |
| Fastgpt (`fastgpt-leez-tech`) | 7 次 |
| Status (`status-leez-tech`) | 8 次 |
| Ark (`ark-intel-com`) | 10 次 |
| Gitcode (`gitcode-com`) | 4 次 |
| Ccgather (`ccgather-com`) | 4 次 |
| Clayrune (`clayrune-io`) | 15 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 4 次 |
| Demo (`demo-whodb-com`) | 4 次 |
| Hevolve (`hevolve-ai`) | 4 次 |
| Internhack (`internhack-xyz`) | 4 次 |
| Local-mcp (`local-mcp-com`) | 4 次 |
| Memstack (`memstack-pro`) | 4 次 |
| Os (`os-ryo-lu`) | 4 次 |
| Sprite (`sprite-gorest-ai`) | 4 次 |
| Bks (`bks-indevs-in`) | 4 次 |
| Caiji (`caiji-cyou`) | 4 次 |
| Console (`console-cloud-tencent-com`) | 4 次 |
| Sonarcloud (`sonarcloud-io`) | 4 次 |
| Electronforge (`electronforge-io`) | 4 次 |
| Adult (`adult-contents-fc2-com`) | 4 次 |
| Sina (`sina-dev`) | 2 次 |
| Provider (`provider-com`) | 4 次 |
| Tcl (`tcl-tk`) | 11 次 |
| Console (`console-tencentcloud-com`) | 4 次 |
| Doc (`doc-libsodium-org`) | 4 次 |
| Code (`code-usgs-gov`) | 16 次 |
| Cs (`cs-waikato-ac-nz`) | 4 次 |
| Db (`db-jodd-org`) | 4 次 |
| Developer (`developer-jdcloud-com`) | 4 次 |
| Docs (`docs-chartsql-com`) | 4 次 |
| Lagarto (`lagarto-jodd-org`) | 4 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 4 次 |
| Maplesoft (`maplesoft-com`) | 4 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 4 次 |
| Petite (`petite-jodd-org`) | 4 次 |
| Primeton (`primeton-com`) | 4 次 |
| Props (`props-jodd-org`) | 4 次 |
| Proxetta (`proxetta-jodd-org`) | 4 次 |
| Pulse-commerce (`pulse-commerce-com`) | 4 次 |
| Wiki (`wiki-wocommunity-org`) | 4 次 |
| Chatgpt (`chatgpt-com`) | 4 次 |
| Jwebmp (`jwebmp-com`) | 4 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 4 次 |
| 104 (`104-com-tw`) | 21 次 |
| Ngrok (`ngrok-com`) | 4 次 |
| R (`r-jina-ai`) | 3 次 |
| Aov (`aov-cc`) | 4 次 |
| Opencv (`opencv-org`) | 4 次 |
| Xget (`xget-xi-xu-me`) | 4 次 |
| 53kf (`53kf-com`) | 4 次 |
| Agent (`agent-xfyun-cn`) | 4 次 |
| Agents (`agents-baidu-com`) | 4 次 |
| Aidaxue (`aidaxue-com`) | 4 次 |
| Aigc (`aigc-baidu-com`) | 4 次 |
| Betteryeah (`betteryeah-com`) | 14 次 |
| Biaodaren (`biaodaren-manaont-com`) | 4 次 |
| Boomy (`boomy-com`) | 4 次 |
| Chanjing (`chanjing-cc`) | 4 次 |
| Chat (`chat-openai-com`) | 4 次 |
| Chatglm (`chatglm-cn`) | 4 次 |
| Claid (`claid-ai`) | 4 次 |
| Class (`class-hujiang-com`) | 4 次 |
| Classpoint (`classpoint-io`) | 26 次 |
| Danjuanapp (`danjuanapp-com`) | 4 次 |
| Data (`data-xiguaji-com`) | 4 次 |
| Designer (`designer-microsoft-com`) | 4 次 |
| Dezgo (`dezgo-com`) | 4 次 |
| Digen (`digen-ai`) | 4 次 |
| Docmee (`docmee-cn`) | 4 次 |
| Douchacha (`douchacha-com`) | 4 次 |
| Eudic (`eudic-net`) | 6 次 |
| Fanyi (`fanyi-xfyun-cn`) | 4 次 |
| Fanyi (`fanyi-youdao-com`) | 4 次 |
| Flowus (`flowus-cn`) | 4 次 |
| Front (`front-com`) | 13 次 |
| Genmo (`genmo-ai`) | 13 次 |
| Hiecho (`hiecho-youdao-com`) | 4 次 |
| Icourse163 (`icourse163-org`) | 4 次 |
| Koyfin (`koyfin-com`) | 4 次 |
| Langgpt (`langgpt-ai`) | 4 次 |
| Maas (`maas-xfyun-cn`) | 4 次 |
| Miocai (`miocai-com`) | 4 次 |
| Mixo (`mixo-io`) | 13 次 |
| N (`n-cn`) | 4 次 |
| One (`one-alimama-com`) | 4 次 |
| Pdf365 (`pdf365-cn`) | 4 次 |
| Pkulaw (`pkulaw-com`) | 6 次 |
| Polyv (`polyv-net`) | 4 次 |
| Ppt (`ppt-101-com`) | 4 次 |
| Publer (`publer-com`) | 4 次 |
| Qian-gua (`qian-gua-com`) | 4 次 |
| Reamaze (`reamaze-com`) | 4 次 |
| Rork (`rork-com`) | 21 次 |
| Seekout (`seekout-com`) | 4 次 |
| Sinoclick (`sinoclick-com`) | 4 次 |
| Stepfun (`stepfun-com`) | 4 次 |
| Tools (`tools-pdf24-org`) | 4 次 |
| Tubebuddy (`tubebuddy-com`) | 4 次 |
| Web (`web-baimiaoapp-com`) | 4 次 |
| Wrd (`wrd-cn`) | 4 次 |
| Wukong (`wukong-com`) | 5 次 |
| Wxb (`wxb-com`) | 4 次 |
| Xd (`xd-newrank-cn`) | 4 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 4 次 |
| Xiaoi (`xiaoi-com`) | 4 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 4 次 |
| Yuanqi (`yuanqi-tencent-com`) | 4 次 |
| Yunzhiai (`yunzhiai-cn`) | 5 次 |
| Zh (`zh-d2l-ai`) | 15 次 |
| Zhaopin (`zhaopin-com`) | 4 次 |
| Zhibojiajia (`zhibojiajia-com`) | 4 次 |
| Zj (`zj-xfyun-cn`) | 4 次 |
| Zhipin (`zhipin-com`) | 4 次 |
| Panjaya (`panjaya-ai`) | 4 次 |
| Apifile (`apifile-woozooo-com`) | 12 次 |
| Zlib (`zlib-net`) | 4 次 |
| Doxygen (`doxygen-nl`) | 4 次 |
| Ai-solutions (`ai-solutions-com`) | 4 次 |
| Allatori (`allatori-com`) | 4 次 |
| Dbvis (`dbvis-com`) | 4 次 |
| Exceljava (`exceljava-com`) | 4 次 |
| Itemanalysis (`itemanalysis-com`) | 4 次 |
| Knopflerfish (`knopflerfish-org`) | 4 次 |
| Randelshofer (`randelshofer-ch`) | 4 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 4 次 |
| Singularsys (`singularsys-com`) | 4 次 |
| Voltactivedata (`voltactivedata-com`) | 4 次 |
| Bito (`bito-ai`) | 4 次 |
| Git (`git-blob42-xyz`) | 4 次 |
| Langfuse (`langfuse-com`) | 4 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 4 次 |
| Gofile (`gofile-io`) | 4 次 |
| Paperscope (`paperscope-ai`) | 4 次 |
| Higson (`higson-io`) | 4 次 |
| Quantnet (`quantnet-com`) | 6 次 |
| Privacy (`privacy-qq-com`) | 4 次 |
| Benlester (`benlester-me`) | 4 次 |
| Github-proxy (`github-proxy-com`) | 4 次 |
| Preemptive (`preemptive-com`) | 4 次 |
| Travis-ci (`travis-ci-com`) | 4 次 |
| Gowinston (`gowinston-ai`) | 4 次 |
| Img (`img-yourdomain-com`) | 4 次 |
| Sora (`sora-chatgpt-com`) | 7 次 |
| Nvaccess (`nvaccess-org`) | 4 次 |
| Zhida (`zhida-zhihu-com`) | 4 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 237 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **244** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（899 个）。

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
