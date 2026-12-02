# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址 + 节点状态看板）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-02T03:04:45Z**，每 6 小时刷新一次。当前 ✅ **84** 通过校验 / ⚠️ **157** 不稳定 / ⚰️ **4926** 已失效归档。

## 核心特性

- **242 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 69ms | V6 | 4.41 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 85ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 3 | 100ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 4 | 102ms | Github | 2.92 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 5 | 104ms | Cdn | 3.93 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 6 | 108ms | Gh | 3.28 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 7 | 108ms | Git | 3.16 MB/s | `https://git.820828.xyz` | 通用代理 |
| 8 | 112ms | Github | 2.76 MB/s | `https://github.880824.xyz` | 通用代理 |
| 9 | 114ms | Gh | 2.72 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 10 | 114ms | Ghp | 2.14 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 11 | 116ms | Github | 2.96 MB/s | `https://github.788787.xyz` | 通用代理 |
| 12 | 118ms | Git | 3.07 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 13 | 120ms | Gp | 3.45 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 14 | 122ms | Github | 2.88 MB/s | `https://github.ihnic.com` | 通用代理 |
| 15 | 123ms | Proxy | 4.16 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 16 | 124ms | Hub | 2.43 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 17 | 125ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 18 | 126ms | Gh | 2.74 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 19 | 130ms | Github | 4.01 MB/s | `https://github.boringhex.top` | 通用代理 |
| 20 | 133ms | GH Monlor | 1.58 MB/s | `https://gh.monlor.com` | 通用代理 |
| 21 | 134ms | GH-Proxy | 1.72 MB/s | `https://gh-proxy.com` | 通用代理 |
| 22 | 136ms | V4 | 3.37 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 23 | 138ms | Gh | 3.22 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 24 | 140ms | Ghproxy | 3.6 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 25 | 146ms | Ggg | 2.12 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 26 | 147ms | Tvv | 2.5 MB/s | `https://tvv.tw` | 通用代理 |
| 27 | 149ms | Edgeone | 4.34 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 28 | 152ms | GH-Proxy Org | 1.73 MB/s | `https://gh-proxy.org` | 通用代理 |
| 29 | 158ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 30 | 161ms | Gh | 2.17 MB/s | `https://gh.chjina.com` | 通用代理 |
| 31 | 169ms | Jiashu | 3.19 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 32 | 173ms | Cors | 1.68 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 33 | 178ms | Edgeone | 3.17 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 34 | 179ms | Axisnow | 3.95 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 35 | 182ms | CrashMC CDN | 2.47 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 36 | 186ms | Cdn | 3.0 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 37 | 193ms | Gh | 0.57 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 38 | 194ms | Ghproxy | 0.69 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 39 | 195ms | FastGit CC | 1.78 MB/s | `https://fastgit.cc` | 通用代理 |
| 40 | 207ms | Gitproxy | 2.73 MB/s | `https://gitproxy.mrhjx.cn` | 通用代理 |
| 41 | 210ms | Github | 2.66 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 42 | 215ms | Hk | 3.11 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 43 | 224ms | Ghproxy | 0.64 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 44 | 225ms | Gh | 3.0 MB/s | `https://gh.idayer.com` | 通用代理 |
| 45 | 228ms | Github | 3.63 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 46 | 229ms | Github | 2.99 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 47 | 240ms | GHFast | 0.55 MB/s | `https://ghfast.top` | 通用代理 |
| 48 | 243ms | Getgit | 2.91 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 49 | 256ms | Github | 0.17 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 50 | 270ms | Cfkua | 2.75 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 51 | 271ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 52 | 288ms | Gh | 0.69 MB/s | `https://gh.noki.icu` | 通用代理 |
| 53 | 306ms | Proxy | 1.65 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 54 | 308ms | Github | 3.37 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 55 | 309ms | V6 | 2.51 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 56 | 310ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 57 | 312ms | Fastfile | 1.84 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 58 | 324ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 59 | 325ms | Gh | 0.7 MB/s | `https://gh.padao.fun` | 通用代理 |
| 60 | 332ms | Ghproxy | 3.31 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 61 | 340ms | Gh | 0.47 MB/s | `https://gh.ddlc.top` | 通用代理 |
| 62 | 349ms | Ghproxy | 0.54 MB/s | `https://ghproxy.it` | 通用代理 |
| 63 | 366ms | YYLX Git | 0.53 MB/s | `https://git.yylx.win` | 通用代理 |
| 64 | 371ms | Gh | 0.84 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 65 | 420ms | Hub | 0.45 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 66 | 460ms | Ghm | 1.24 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 67 | 503ms | Gh | 0.27 MB/s | `https://gh.39.al` | 通用代理 |
| 68 | 572ms | Ednovas Mirror | 0.42 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 69 | 615ms | Gh | 0.13 MB/s | `https://gh.dpik.top` | 通用代理 |
| 70 | 719ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 71 | 722ms | Gitproxy | 0.15 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 72 | 738ms | Ghproxy | 0.23 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 73 | 836ms | Github | 0.22 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 74 | 849ms | Git | 0.2 MB/s | `https://git.tangbai.cc` | 通用代理 |
| 75 | 850ms | GHFile Geekertao | 0.12 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 76 | 855ms | Gh | 1.52 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 77 | 975ms | Git | 0.12 MB/s | `https://git.669966.xyz` | 通用代理 |
| 78 | 1572ms | Web | 0.18 MB/s | `https://web.archive.org` | 通用代理 |
| 79 | 1703ms | Wget | 0.17 MB/s | `https://wget.la` | 通用代理 |
| 80 | 2006ms | G | 0.21 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 81 | 2402ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 82 | 2592ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 83 | 2632ms | GHProxy MonkeyRay | 0.16 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 84 | 2713ms | GH Nxnow | 0.44 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 85 | 6286ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（157 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GHProxy Net (`ghproxy-net`) | 1 次 |
| Github (`github-chenc-dev`) | 27 次 |
| Kenyu (`kenyu-ggff-net`) | 2 次 |
| Yourdomain (`yourdomain-com`) | 6 次 |
| Atomgit (`atomgit-com`) | 6 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 6 次 |
| Mimo (`mimo-mi-com`) | 6 次 |
| Terranor (`terranor-no`) | 6 次 |
| Manual (`manual-getsurfboard-com`) | 6 次 |
| Code (`code-leez-tech`) | 10 次 |
| Fastgpt (`fastgpt-leez-tech`) | 9 次 |
| Status (`status-leez-tech`) | 10 次 |
| Ark (`ark-intel-com`) | 12 次 |
| Gitcode (`gitcode-com`) | 6 次 |
| Ccgather (`ccgather-com`) | 6 次 |
| Clayrune (`clayrune-io`) | 17 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 6 次 |
| Demo (`demo-whodb-com`) | 6 次 |
| Hevolve (`hevolve-ai`) | 6 次 |
| Internhack (`internhack-xyz`) | 6 次 |
| Local-mcp (`local-mcp-com`) | 6 次 |
| Memstack (`memstack-pro`) | 6 次 |
| Os (`os-ryo-lu`) | 6 次 |
| Sprite (`sprite-gorest-ai`) | 6 次 |
| Bks (`bks-indevs-in`) | 6 次 |
| Caiji (`caiji-cyou`) | 6 次 |
| Console (`console-cloud-tencent-com`) | 6 次 |
| Sonarcloud (`sonarcloud-io`) | 6 次 |
| Electronforge (`electronforge-io`) | 6 次 |
| Adult (`adult-contents-fc2-com`) | 6 次 |
| Sina (`sina-dev`) | 4 次 |
| Provider (`provider-com`) | 6 次 |
| Tcl (`tcl-tk`) | 13 次 |
| Console (`console-tencentcloud-com`) | 6 次 |
| Doc (`doc-libsodium-org`) | 6 次 |
| Github (`github-dpik-top`) | 2 次 |
| Ghproxy (`ghproxy-vip`) | 1 次 |
| Code (`code-usgs-gov`) | 18 次 |
| Cs (`cs-waikato-ac-nz`) | 6 次 |
| Db (`db-jodd-org`) | 6 次 |
| Developer (`developer-jdcloud-com`) | 6 次 |
| Docs (`docs-chartsql-com`) | 6 次 |
| Lagarto (`lagarto-jodd-org`) | 6 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 6 次 |
| Maplesoft (`maplesoft-com`) | 6 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 6 次 |
| Petite (`petite-jodd-org`) | 6 次 |
| Primeton (`primeton-com`) | 6 次 |
| Props (`props-jodd-org`) | 6 次 |
| Proxetta (`proxetta-jodd-org`) | 6 次 |
| Pulse-commerce (`pulse-commerce-com`) | 6 次 |
| Wiki (`wiki-wocommunity-org`) | 6 次 |
| Chatgpt (`chatgpt-com`) | 6 次 |
| Jwebmp (`jwebmp-com`) | 6 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 6 次 |
| 104 (`104-com-tw`) | 23 次 |
| Ngrok (`ngrok-com`) | 6 次 |
| R (`r-jina-ai`) | 5 次 |
| Aov (`aov-cc`) | 6 次 |
| Opencv (`opencv-org`) | 6 次 |
| Xget (`xget-xi-xu-me`) | 6 次 |
| 53kf (`53kf-com`) | 6 次 |
| Agent (`agent-xfyun-cn`) | 6 次 |
| Agents (`agents-baidu-com`) | 6 次 |
| Aidaxue (`aidaxue-com`) | 6 次 |
| Aigc (`aigc-baidu-com`) | 6 次 |
| Betteryeah (`betteryeah-com`) | 16 次 |
| Biaodaren (`biaodaren-manaont-com`) | 6 次 |
| Boomy (`boomy-com`) | 6 次 |
| Chanjing (`chanjing-cc`) | 6 次 |
| Chat (`chat-openai-com`) | 6 次 |
| Chatglm (`chatglm-cn`) | 6 次 |
| Claid (`claid-ai`) | 6 次 |
| Class (`class-hujiang-com`) | 6 次 |
| Danjuanapp (`danjuanapp-com`) | 6 次 |
| Data (`data-xiguaji-com`) | 6 次 |
| Designer (`designer-microsoft-com`) | 6 次 |
| Dezgo (`dezgo-com`) | 6 次 |
| Digen (`digen-ai`) | 6 次 |
| Docmee (`docmee-cn`) | 6 次 |
| Douchacha (`douchacha-com`) | 6 次 |
| Eudic (`eudic-net`) | 8 次 |
| Fanyi (`fanyi-xfyun-cn`) | 6 次 |
| Fanyi (`fanyi-youdao-com`) | 6 次 |
| Flowus (`flowus-cn`) | 6 次 |
| Front (`front-com`) | 15 次 |
| Genmo (`genmo-ai`) | 15 次 |
| Hiecho (`hiecho-youdao-com`) | 6 次 |
| Icourse163 (`icourse163-org`) | 6 次 |
| Koyfin (`koyfin-com`) | 6 次 |
| Langgpt (`langgpt-ai`) | 6 次 |
| Maas (`maas-xfyun-cn`) | 6 次 |
| Miocai (`miocai-com`) | 6 次 |
| Mixo (`mixo-io`) | 15 次 |
| N (`n-cn`) | 6 次 |
| One (`one-alimama-com`) | 6 次 |
| Pdf365 (`pdf365-cn`) | 6 次 |
| Polyv (`polyv-net`) | 6 次 |
| Ppt (`ppt-101-com`) | 6 次 |
| Publer (`publer-com`) | 6 次 |
| Qian-gua (`qian-gua-com`) | 6 次 |
| Reamaze (`reamaze-com`) | 6 次 |
| Rork (`rork-com`) | 23 次 |
| Seekout (`seekout-com`) | 6 次 |
| Sinoclick (`sinoclick-com`) | 6 次 |
| Stepfun (`stepfun-com`) | 6 次 |
| Tools (`tools-pdf24-org`) | 6 次 |
| Tubebuddy (`tubebuddy-com`) | 6 次 |
| Web (`web-baimiaoapp-com`) | 6 次 |
| Wrd (`wrd-cn`) | 6 次 |
| Wukong (`wukong-com`) | 7 次 |
| Wxb (`wxb-com`) | 6 次 |
| Xd (`xd-newrank-cn`) | 6 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 6 次 |
| Xiaoi (`xiaoi-com`) | 6 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 6 次 |
| Yuanqi (`yuanqi-tencent-com`) | 6 次 |
| Yunzhiai (`yunzhiai-cn`) | 7 次 |
| Zh (`zh-d2l-ai`) | 17 次 |
| Zhaopin (`zhaopin-com`) | 6 次 |
| Zhibojiajia (`zhibojiajia-com`) | 6 次 |
| Zj (`zj-xfyun-cn`) | 6 次 |
| Zhipin (`zhipin-com`) | 6 次 |
| Panjaya (`panjaya-ai`) | 6 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 1 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 1 次 |
| Apifile (`apifile-woozooo-com`) | 14 次 |
| Zlib (`zlib-net`) | 6 次 |
| Doxygen (`doxygen-nl`) | 6 次 |
| Ai-solutions (`ai-solutions-com`) | 6 次 |
| Allatori (`allatori-com`) | 6 次 |
| Dbvis (`dbvis-com`) | 6 次 |
| Exceljava (`exceljava-com`) | 6 次 |
| Itemanalysis (`itemanalysis-com`) | 6 次 |
| Knopflerfish (`knopflerfish-org`) | 6 次 |
| Randelshofer (`randelshofer-ch`) | 6 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 6 次 |
| Singularsys (`singularsys-com`) | 6 次 |
| Voltactivedata (`voltactivedata-com`) | 6 次 |
| Bito (`bito-ai`) | 6 次 |
| Git (`git-blob42-xyz`) | 6 次 |
| Langfuse (`langfuse-com`) | 6 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 6 次 |
| Gofile (`gofile-io`) | 6 次 |
| Paperscope (`paperscope-ai`) | 6 次 |
| Higson (`higson-io`) | 6 次 |
| Quantnet (`quantnet-com`) | 8 次 |
| Privacy (`privacy-qq-com`) | 6 次 |
| Benlester (`benlester-me`) | 6 次 |
| Github-proxy (`github-proxy-com`) | 6 次 |
| Preemptive (`preemptive-com`) | 6 次 |
| Travis-ci (`travis-ci-com`) | 6 次 |
| Gowinston (`gowinston-ai`) | 6 次 |
| Img (`img-yourdomain-com`) | 6 次 |
| Sora (`sora-chatgpt-com`) | 9 次 |
| Nvaccess (`nvaccess-org`) | 6 次 |
| Zhida (`zhida-zhihu-com`) | 6 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 235 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **242** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（4926 个）。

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
