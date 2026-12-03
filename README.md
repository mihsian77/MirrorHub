# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址 + 节点状态看板）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-03T00:48:24Z**，每 6 小时刷新一次。当前 ✅ **87** 通过校验 / ⚠️ **152** 不稳定 / ⚰️ **4954** 已失效归档。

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
| 1 | 59ms | Cdn | 2.99 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 2 | 68ms | V6 | 4.13 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 3 | 77ms | V4 | 4.12 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 4 | 82ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 5 | 98ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 6 | 99ms | Edgeone | 3.36 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 7 | 104ms | Axisnow | 4.42 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 8 | 107ms | Cdn | 2.7 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 9 | 112ms | Ghp | 2.93 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 10 | 113ms | Edgeone | 2.59 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 11 | 113ms | Github | 3.14 MB/s | `https://github.880824.xyz` | 通用代理 |
| 12 | 117ms | Github | 3.17 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 13 | 119ms | Git | 2.84 MB/s | `https://git.820828.xyz` | 通用代理 |
| 14 | 121ms | Github | 3.33 MB/s | `https://github.788787.xyz` | 通用代理 |
| 15 | 123ms | Gh | 2.38 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 16 | 124ms | Gh | 2.78 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 17 | 125ms | Github | 2.75 MB/s | `https://github.boringhex.top` | 通用代理 |
| 18 | 126ms | Hub | 2.96 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 19 | 126ms | Proxy | 3.45 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 20 | 128ms | Git | 2.97 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 21 | 130ms | Gp | 2.7 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 22 | 132ms | Github | 2.89 MB/s | `https://github.ihnic.com` | 通用代理 |
| 23 | 134ms | Gh | 2.7 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 24 | 134ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 25 | 135ms | Tvv | 1.79 MB/s | `https://tvv.tw` | 通用代理 |
| 26 | 137ms | GH-Proxy | 2.85 MB/s | `https://gh-proxy.com` | 通用代理 |
| 27 | 138ms | Gh | 2.01 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 28 | 141ms | GH Monlor | 1.08 MB/s | `https://gh.monlor.com` | 通用代理 |
| 29 | 141ms | GH-Proxy Org | 2.49 MB/s | `https://gh-proxy.org` | 通用代理 |
| 30 | 141ms | Ghproxy | 2.74 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 31 | 144ms | Jiashu | 2.67 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 32 | 149ms | Hk | 2.19 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 33 | 152ms | Ghproxy | 4.2 MB/s | `https://ghproxy.cxkpro.top` | 通用代理 |
| 34 | 156ms | Ggg | 2.44 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 35 | 157ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 36 | 162ms | Github | 2.66 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 37 | 163ms | Gh | 2.07 MB/s | `https://gh.chjina.com` | 通用代理 |
| 38 | 165ms | Cors | 2.2 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 39 | 169ms | V6 | 3.0 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 40 | 178ms | Github | 2.56 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 41 | 180ms | FastGit CC | 1.42 MB/s | `https://fastgit.cc` | 通用代理 |
| 42 | 183ms | Github | 2.84 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 43 | 185ms | Ghproxy | 1.13 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 44 | 193ms | Github | 3.1 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 45 | 195ms | Gh | 1.4 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 46 | 200ms | CrashMC CDN | 1.36 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 47 | 202ms | Github | 0.25 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 48 | 218ms | Gh | 1.44 MB/s | `https://gh.idayer.com` | 通用代理 |
| 49 | 219ms | GHFast | 0.96 MB/s | `https://ghfast.top` | 通用代理 |
| 50 | 221ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 51 | 226ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 52 | 229ms | Ghproxy | 0.91 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 53 | 232ms | Gitproxy | 3.95 MB/s | `https://gitproxy.mrhjx.cn` | 通用代理 |
| 54 | 237ms | Proxy | 2.04 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 55 | 243ms | Fastfile | 1.73 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 56 | 260ms | Getgit | 3.17 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 57 | 269ms | Ghproxy | 1.22 MB/s | `https://ghproxy.vip` | 通用代理 |
| 58 | 281ms | Ghproxy | 1.03 MB/s | `https://ghproxy.it` | 通用代理 |
| 59 | 295ms | Gh | 0.95 MB/s | `https://gh.ddlc.top` | 通用代理 |
| 60 | 301ms | Gh | 0.52 MB/s | `https://gh.noki.icu` | 通用代理 |
| 61 | 302ms | Ghm | 1.61 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 62 | 306ms | Github-proxy | 0.68 MB/s | `https://github-proxy.memory-echoes.cn` | 通用代理 |
| 63 | 310ms | Github | 2.64 MB/s | `https://github.dpik.top` | 通用代理 |
| 64 | 312ms | Cfkua | 1.99 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 65 | 315ms | Gh | 0.66 MB/s | `https://gh.padao.fun` | 通用代理 |
| 66 | 325ms | YYLX Git | 1.59 MB/s | `https://git.yylx.win` | 通用代理 |
| 67 | 352ms | Ghproxy | 0.53 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 68 | 385ms | Gh | 0.7 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 69 | 399ms | Gh | 0.93 MB/s | `https://gh.39.al` | 通用代理 |
| 70 | 407ms | Gh | 0.67 MB/s | `https://gh.dpik.top` | 通用代理 |
| 71 | 433ms | Hub | 0.28 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 72 | 457ms | Ednovas Mirror | 0.36 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 73 | 465ms | GHProxy Net | - | `https://ghproxy.net` | 通用代理 |
| 74 | 684ms | Gitproxy | 0.23 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 75 | 697ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 76 | 711ms | Ghproxy | 0.44 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 77 | 736ms | GHFile Geekertao | 1.47 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 78 | 797ms | Gh | 0.67 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 79 | 816ms | Git | 0.09 MB/s | `https://git.669966.xyz` | 通用代理 |
| 80 | 834ms | Git | 0.29 MB/s | `https://git.tangbai.cc` | 通用代理 |
| 81 | 884ms | Github | 0.43 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 82 | 1189ms | Web | 0.23 MB/s | `https://web.archive.org` | 通用代理 |
| 83 | 1236ms | Wget | 0.22 MB/s | `https://wget.la` | 通用代理 |
| 84 | 1748ms | G | 0.24 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 85 | 1800ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 86 | 1940ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 87 | 2498ms | GHProxy MonkeyRay | 0.08 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 88 | 6390ms | Proxy | 0.03 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（152 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GitClone (`gitclone-com`) | 2 次 |
| Kenyu (`kenyu-ggff-net`) | 5 次 |
| Yourdomain (`yourdomain-com`) | 9 次 |
| Atomgit (`atomgit-com`) | 9 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 9 次 |
| Proxy (`proxy-vvvv-ee`) | 3 次 |
| Mimo (`mimo-mi-com`) | 9 次 |
| Terranor (`terranor-no`) | 9 次 |
| Manual (`manual-getsurfboard-com`) | 9 次 |
| Code (`code-leez-tech`) | 13 次 |
| Fastgpt (`fastgpt-leez-tech`) | 12 次 |
| Status (`status-leez-tech`) | 13 次 |
| Ark (`ark-intel-com`) | 15 次 |
| Gitcode (`gitcode-com`) | 9 次 |
| Ccgather (`ccgather-com`) | 9 次 |
| Clayrune (`clayrune-io`) | 20 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 9 次 |
| Demo (`demo-whodb-com`) | 9 次 |
| Hevolve (`hevolve-ai`) | 9 次 |
| Internhack (`internhack-xyz`) | 9 次 |
| Local-mcp (`local-mcp-com`) | 9 次 |
| Memstack (`memstack-pro`) | 9 次 |
| Os (`os-ryo-lu`) | 9 次 |
| Sprite (`sprite-gorest-ai`) | 9 次 |
| Bks (`bks-indevs-in`) | 9 次 |
| Caiji (`caiji-cyou`) | 9 次 |
| Console (`console-cloud-tencent-com`) | 9 次 |
| Sonarcloud (`sonarcloud-io`) | 9 次 |
| Electronforge (`electronforge-io`) | 9 次 |
| Adult (`adult-contents-fc2-com`) | 9 次 |
| Sina (`sina-dev`) | 7 次 |
| Provider (`provider-com`) | 9 次 |
| Tcl (`tcl-tk`) | 16 次 |
| Console (`console-tencentcloud-com`) | 9 次 |
| Doc (`doc-libsodium-org`) | 9 次 |
| Code (`code-usgs-gov`) | 21 次 |
| Cs (`cs-waikato-ac-nz`) | 9 次 |
| Db (`db-jodd-org`) | 9 次 |
| Developer (`developer-jdcloud-com`) | 9 次 |
| Docs (`docs-chartsql-com`) | 9 次 |
| Lagarto (`lagarto-jodd-org`) | 9 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 9 次 |
| Maplesoft (`maplesoft-com`) | 9 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 9 次 |
| Petite (`petite-jodd-org`) | 9 次 |
| Primeton (`primeton-com`) | 9 次 |
| Props (`props-jodd-org`) | 9 次 |
| Proxetta (`proxetta-jodd-org`) | 9 次 |
| Pulse-commerce (`pulse-commerce-com`) | 9 次 |
| Wiki (`wiki-wocommunity-org`) | 9 次 |
| Chatgpt (`chatgpt-com`) | 9 次 |
| Jwebmp (`jwebmp-com`) | 9 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 9 次 |
| 104 (`104-com-tw`) | 26 次 |
| Ngrok (`ngrok-com`) | 9 次 |
| R (`r-jina-ai`) | 8 次 |
| Aov (`aov-cc`) | 9 次 |
| Opencv (`opencv-org`) | 9 次 |
| Xget (`xget-xi-xu-me`) | 9 次 |
| 53kf (`53kf-com`) | 9 次 |
| Agent (`agent-xfyun-cn`) | 9 次 |
| Agents (`agents-baidu-com`) | 9 次 |
| Aidaxue (`aidaxue-com`) | 9 次 |
| Aigc (`aigc-baidu-com`) | 9 次 |
| Betteryeah (`betteryeah-com`) | 19 次 |
| Biaodaren (`biaodaren-manaont-com`) | 9 次 |
| Boomy (`boomy-com`) | 9 次 |
| Chanjing (`chanjing-cc`) | 9 次 |
| Chat (`chat-openai-com`) | 9 次 |
| Chatglm (`chatglm-cn`) | 9 次 |
| Claid (`claid-ai`) | 9 次 |
| Class (`class-hujiang-com`) | 9 次 |
| Danjuanapp (`danjuanapp-com`) | 9 次 |
| Data (`data-xiguaji-com`) | 9 次 |
| Designer (`designer-microsoft-com`) | 9 次 |
| Dezgo (`dezgo-com`) | 9 次 |
| Digen (`digen-ai`) | 9 次 |
| Docmee (`docmee-cn`) | 9 次 |
| Douchacha (`douchacha-com`) | 9 次 |
| Eudic (`eudic-net`) | 11 次 |
| Fanyi (`fanyi-xfyun-cn`) | 9 次 |
| Fanyi (`fanyi-youdao-com`) | 9 次 |
| Flowus (`flowus-cn`) | 9 次 |
| Front (`front-com`) | 18 次 |
| Genmo (`genmo-ai`) | 18 次 |
| Hiecho (`hiecho-youdao-com`) | 9 次 |
| Icourse163 (`icourse163-org`) | 9 次 |
| Koyfin (`koyfin-com`) | 9 次 |
| Langgpt (`langgpt-ai`) | 9 次 |
| Maas (`maas-xfyun-cn`) | 9 次 |
| Miocai (`miocai-com`) | 9 次 |
| Mixo (`mixo-io`) | 18 次 |
| N (`n-cn`) | 9 次 |
| One (`one-alimama-com`) | 9 次 |
| Pdf365 (`pdf365-cn`) | 9 次 |
| Polyv (`polyv-net`) | 9 次 |
| Ppt (`ppt-101-com`) | 9 次 |
| Publer (`publer-com`) | 9 次 |
| Qian-gua (`qian-gua-com`) | 9 次 |
| Reamaze (`reamaze-com`) | 9 次 |
| Rork (`rork-com`) | 26 次 |
| Seekout (`seekout-com`) | 9 次 |
| Sinoclick (`sinoclick-com`) | 9 次 |
| Stepfun (`stepfun-com`) | 9 次 |
| Tools (`tools-pdf24-org`) | 9 次 |
| Tubebuddy (`tubebuddy-com`) | 9 次 |
| Web (`web-baimiaoapp-com`) | 9 次 |
| Wrd (`wrd-cn`) | 9 次 |
| Wxb (`wxb-com`) | 9 次 |
| Xd (`xd-newrank-cn`) | 9 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 9 次 |
| Xiaoi (`xiaoi-com`) | 9 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 9 次 |
| Yuanqi (`yuanqi-tencent-com`) | 9 次 |
| Yunzhiai (`yunzhiai-cn`) | 10 次 |
| Zh (`zh-d2l-ai`) | 20 次 |
| Zhaopin (`zhaopin-com`) | 9 次 |
| Zhibojiajia (`zhibojiajia-com`) | 9 次 |
| Zj (`zj-xfyun-cn`) | 9 次 |
| Zhipin (`zhipin-com`) | 9 次 |
| Panjaya (`panjaya-ai`) | 9 次 |
| Apifile (`apifile-woozooo-com`) | 17 次 |
| Zlib (`zlib-net`) | 9 次 |
| Doxygen (`doxygen-nl`) | 9 次 |
| Ai-solutions (`ai-solutions-com`) | 9 次 |
| Allatori (`allatori-com`) | 9 次 |
| Dbvis (`dbvis-com`) | 9 次 |
| Exceljava (`exceljava-com`) | 9 次 |
| Itemanalysis (`itemanalysis-com`) | 9 次 |
| Knopflerfish (`knopflerfish-org`) | 9 次 |
| Randelshofer (`randelshofer-ch`) | 9 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 9 次 |
| Singularsys (`singularsys-com`) | 9 次 |
| Voltactivedata (`voltactivedata-com`) | 9 次 |
| Bito (`bito-ai`) | 9 次 |
| Git (`git-blob42-xyz`) | 9 次 |
| Langfuse (`langfuse-com`) | 9 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 9 次 |
| Gofile (`gofile-io`) | 9 次 |
| Paperscope (`paperscope-ai`) | 9 次 |
| Higson (`higson-io`) | 9 次 |
| Quantnet (`quantnet-com`) | 11 次 |
| Privacy (`privacy-qq-com`) | 9 次 |
| Benlester (`benlester-me`) | 9 次 |
| Github-proxy (`github-proxy-com`) | 9 次 |
| Preemptive (`preemptive-com`) | 9 次 |
| Travis-ci (`travis-ci-com`) | 9 次 |
| Gowinston (`gowinston-ai`) | 9 次 |
| Img (`img-yourdomain-com`) | 9 次 |
| Sora (`sora-chatgpt-com`) | 12 次 |
| Nvaccess (`nvaccess-org`) | 9 次 |
| Zhida (`zhida-zhihu-com`) | 9 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 233 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **240** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（4954 个）。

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
