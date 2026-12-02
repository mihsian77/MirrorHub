# MirrorHub

最全 GitHub 加速节点维护仓库。自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址 + 节点状态看板）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-02T03:09:56Z**，每 6 小时刷新一次。当前 ✅ **84** 通过校验 / ⚠️ **155** 不稳定 / ⚰️ **4928** 已失效归档。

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
| 1 | 80ms | V6 | 1.54 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 82ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 3 | 88ms | Cdn | 3.31 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 4 | 103ms | V4 | 6.09 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 5 | 103ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 6 | 116ms | Github | 1.45 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 7 | 119ms | Git | 1.54 MB/s | `https://git.820828.xyz` | 通用代理 |
| 8 | 120ms | Edgeone | 5.39 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 9 | 120ms | Github | 1.17 MB/s | `https://github.880824.xyz` | 通用代理 |
| 10 | 122ms | Ghp | 1.43 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 11 | 124ms | Gh | 1.42 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 12 | 126ms | Github | 1.44 MB/s | `https://github.788787.xyz` | 通用代理 |
| 13 | 127ms | Gh | 1.47 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 14 | 129ms | Proxy | 1.34 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 15 | 131ms | Git | 1.5 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 16 | 131ms | Hub | 1.78 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 17 | 132ms | Ghproxy | 1.38 MB/s | `https://ghproxy.imciel.com` | 通用代理 |
| 18 | 133ms | Github | 1.21 MB/s | `https://github.ihnic.com` | 通用代理 |
| 19 | 134ms | Gp | 1.31 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 20 | 135ms | Gh | 1.23 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 21 | 137ms | GH-Proxy | 1.64 MB/s | `https://gh-proxy.com` | 通用代理 |
| 22 | 139ms | GH Monlor | 1.43 MB/s | `https://gh.monlor.com` | 通用代理 |
| 23 | 140ms | Github | 1.45 MB/s | `https://github.boringhex.top` | 通用代理 |
| 24 | 141ms | Gh | 1.24 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 25 | 142ms | GH-Proxy Org | 1.62 MB/s | `https://gh-proxy.org` | 通用代理 |
| 26 | 144ms | Tvv | 1.42 MB/s | `https://tvv.tw` | 通用代理 |
| 27 | 148ms | Edgeone | 2.96 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 28 | 150ms | Ghproxy | 0.81 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 29 | 158ms | Axisnow | 4.63 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 30 | 158ms | Cdn | 2.81 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 31 | 159ms | Ggg | 1.19 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 32 | 160ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 33 | 165ms | Jiashu | 1.34 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 34 | 166ms | Cors | 1.58 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 35 | 167ms | Gh | 1.49 MB/s | `https://gh.chjina.com` | 通用代理 |
| 36 | 190ms | Hk | 1.95 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 37 | 193ms | Ghproxy | 0.73 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 38 | 194ms | FastGit CC | 1.58 MB/s | `https://fastgit.cc` | 通用代理 |
| 39 | 200ms | CrashMC CDN | 0.84 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 40 | 201ms | Github | 1.84 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 41 | 212ms | Gh | 0.42 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 42 | 216ms | Github | 1.31 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 43 | 226ms | Ghproxy | 0.67 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 44 | 226ms | Github | 0.41 MB/s | `https://github.cnxiaobai.com` | 通用代理 |
| 45 | 227ms | Gh | 1.99 MB/s | `https://gh.idayer.com` | 通用代理 |
| 46 | 227ms | Github | 1.5 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 47 | 235ms | Gitproxy | 1.4 MB/s | `https://gitproxy.mrhjx.cn` | 通用代理 |
| 48 | 236ms | GHFast | 0.56 MB/s | `https://ghfast.top` | 通用代理 |
| 49 | 244ms | Github | 1.48 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 50 | 246ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 51 | 274ms | Ghproxy | 0.73 MB/s | `https://ghproxy.vip` | 通用代理 |
| 52 | 280ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 53 | 287ms | Getgit | 1.58 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 54 | 290ms | Gh | 0.99 MB/s | `https://gh.noki.icu` | 通用代理 |
| 55 | 292ms | Proxy | 1.25 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 56 | 300ms | V6 | 1.05 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 57 | 305ms | Fastfile | 1.21 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 58 | 312ms | Cfkua | 1.36 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 59 | 315ms | Ghproxy | 0.6 MB/s | `https://ghproxy.it` | 通用代理 |
| 60 | 320ms | Gh | 1.22 MB/s | `https://gh.ddlc.top` | 通用代理 |
| 61 | 324ms | Gh | 0.61 MB/s | `https://gh.padao.fun` | 通用代理 |
| 62 | 346ms | YYLX Git | 0.44 MB/s | `https://git.yylx.win` | 通用代理 |
| 63 | 362ms | Ghproxy | 1.63 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 64 | 385ms | Ghm | 0.84 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 65 | 392ms | Gh | 0.97 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 66 | 431ms | Hub | 0.4 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 67 | 434ms | GHProxy Net | - | `https://ghproxy.net` | 通用代理 |
| 68 | 456ms | Gh | 0.54 MB/s | `https://gh.39.al` | 通用代理 |
| 69 | 530ms | Gh | 0.35 MB/s | `https://gh.dpik.top` | 通用代理 |
| 70 | 700ms | Gitproxy | 0.23 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 71 | 707ms | Ghproxy | 0.27 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 72 | 707ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 73 | 848ms | GHFile Geekertao | 0.69 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 74 | 861ms | Git | 0.24 MB/s | `https://git.tangbai.cc` | 通用代理 |
| 75 | 864ms | Gh | 0.89 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 76 | 906ms | Github | 0.39 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 77 | 908ms | Git | 0.29 MB/s | `https://git.669966.xyz` | 通用代理 |
| 78 | 1470ms | Wget | 0.16 MB/s | `https://wget.la` | 通用代理 |
| 79 | 1567ms | Web | 0.08 MB/s | `https://web.archive.org` | 通用代理 |
| 80 | 1716ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 81 | 2184ms | G | 0.2 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 82 | 2311ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 83 | 2574ms | GitClone | - | `https://gitclone.com` | Clone 专用 |
| 84 | 2610ms | GHProxy MonkeyRay | 0.07 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 85 | 6316ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（155 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| Ednovas Mirror (`github-ednovas-xyz`) | 1 次 |
| Kenyu (`kenyu-ggff-net`) | 3 次 |
| Yourdomain (`yourdomain-com`) | 7 次 |
| Atomgit (`atomgit-com`) | 7 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 7 次 |
| Proxy (`proxy-vvvv-ee`) | 1 次 |
| Mimo (`mimo-mi-com`) | 7 次 |
| Terranor (`terranor-no`) | 7 次 |
| Manual (`manual-getsurfboard-com`) | 7 次 |
| Code (`code-leez-tech`) | 11 次 |
| Fastgpt (`fastgpt-leez-tech`) | 10 次 |
| Status (`status-leez-tech`) | 11 次 |
| Ark (`ark-intel-com`) | 13 次 |
| Gitcode (`gitcode-com`) | 7 次 |
| Ccgather (`ccgather-com`) | 7 次 |
| Clayrune (`clayrune-io`) | 18 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 7 次 |
| Demo (`demo-whodb-com`) | 7 次 |
| Hevolve (`hevolve-ai`) | 7 次 |
| Internhack (`internhack-xyz`) | 7 次 |
| Local-mcp (`local-mcp-com`) | 7 次 |
| Memstack (`memstack-pro`) | 7 次 |
| Os (`os-ryo-lu`) | 7 次 |
| Sprite (`sprite-gorest-ai`) | 7 次 |
| Bks (`bks-indevs-in`) | 7 次 |
| Caiji (`caiji-cyou`) | 7 次 |
| Console (`console-cloud-tencent-com`) | 7 次 |
| Sonarcloud (`sonarcloud-io`) | 7 次 |
| Electronforge (`electronforge-io`) | 7 次 |
| Adult (`adult-contents-fc2-com`) | 7 次 |
| Sina (`sina-dev`) | 5 次 |
| Provider (`provider-com`) | 7 次 |
| Tcl (`tcl-tk`) | 14 次 |
| Console (`console-tencentcloud-com`) | 7 次 |
| Doc (`doc-libsodium-org`) | 7 次 |
| Github (`github-dpik-top`) | 3 次 |
| Code (`code-usgs-gov`) | 19 次 |
| Cs (`cs-waikato-ac-nz`) | 7 次 |
| Db (`db-jodd-org`) | 7 次 |
| Developer (`developer-jdcloud-com`) | 7 次 |
| Docs (`docs-chartsql-com`) | 7 次 |
| Lagarto (`lagarto-jodd-org`) | 7 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 7 次 |
| Maplesoft (`maplesoft-com`) | 7 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 7 次 |
| Petite (`petite-jodd-org`) | 7 次 |
| Primeton (`primeton-com`) | 7 次 |
| Props (`props-jodd-org`) | 7 次 |
| Proxetta (`proxetta-jodd-org`) | 7 次 |
| Pulse-commerce (`pulse-commerce-com`) | 7 次 |
| Wiki (`wiki-wocommunity-org`) | 7 次 |
| Chatgpt (`chatgpt-com`) | 7 次 |
| Jwebmp (`jwebmp-com`) | 7 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 7 次 |
| 104 (`104-com-tw`) | 24 次 |
| Ngrok (`ngrok-com`) | 7 次 |
| R (`r-jina-ai`) | 6 次 |
| Aov (`aov-cc`) | 7 次 |
| Opencv (`opencv-org`) | 7 次 |
| Xget (`xget-xi-xu-me`) | 7 次 |
| 53kf (`53kf-com`) | 7 次 |
| Agent (`agent-xfyun-cn`) | 7 次 |
| Agents (`agents-baidu-com`) | 7 次 |
| Aidaxue (`aidaxue-com`) | 7 次 |
| Aigc (`aigc-baidu-com`) | 7 次 |
| Betteryeah (`betteryeah-com`) | 17 次 |
| Biaodaren (`biaodaren-manaont-com`) | 7 次 |
| Boomy (`boomy-com`) | 7 次 |
| Chanjing (`chanjing-cc`) | 7 次 |
| Chat (`chat-openai-com`) | 7 次 |
| Chatglm (`chatglm-cn`) | 7 次 |
| Claid (`claid-ai`) | 7 次 |
| Class (`class-hujiang-com`) | 7 次 |
| Danjuanapp (`danjuanapp-com`) | 7 次 |
| Data (`data-xiguaji-com`) | 7 次 |
| Designer (`designer-microsoft-com`) | 7 次 |
| Dezgo (`dezgo-com`) | 7 次 |
| Digen (`digen-ai`) | 7 次 |
| Docmee (`docmee-cn`) | 7 次 |
| Douchacha (`douchacha-com`) | 7 次 |
| Eudic (`eudic-net`) | 9 次 |
| Fanyi (`fanyi-xfyun-cn`) | 7 次 |
| Fanyi (`fanyi-youdao-com`) | 7 次 |
| Flowus (`flowus-cn`) | 7 次 |
| Front (`front-com`) | 16 次 |
| Genmo (`genmo-ai`) | 16 次 |
| Hiecho (`hiecho-youdao-com`) | 7 次 |
| Icourse163 (`icourse163-org`) | 7 次 |
| Koyfin (`koyfin-com`) | 7 次 |
| Langgpt (`langgpt-ai`) | 7 次 |
| Maas (`maas-xfyun-cn`) | 7 次 |
| Miocai (`miocai-com`) | 7 次 |
| Mixo (`mixo-io`) | 16 次 |
| N (`n-cn`) | 7 次 |
| One (`one-alimama-com`) | 7 次 |
| Pdf365 (`pdf365-cn`) | 7 次 |
| Polyv (`polyv-net`) | 7 次 |
| Ppt (`ppt-101-com`) | 7 次 |
| Publer (`publer-com`) | 7 次 |
| Qian-gua (`qian-gua-com`) | 7 次 |
| Reamaze (`reamaze-com`) | 7 次 |
| Rork (`rork-com`) | 24 次 |
| Seekout (`seekout-com`) | 7 次 |
| Sinoclick (`sinoclick-com`) | 7 次 |
| Stepfun (`stepfun-com`) | 7 次 |
| Tools (`tools-pdf24-org`) | 7 次 |
| Tubebuddy (`tubebuddy-com`) | 7 次 |
| Web (`web-baimiaoapp-com`) | 7 次 |
| Wrd (`wrd-cn`) | 7 次 |
| Wxb (`wxb-com`) | 7 次 |
| Xd (`xd-newrank-cn`) | 7 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 7 次 |
| Xiaoi (`xiaoi-com`) | 7 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 7 次 |
| Yuanqi (`yuanqi-tencent-com`) | 7 次 |
| Yunzhiai (`yunzhiai-cn`) | 8 次 |
| Zh (`zh-d2l-ai`) | 18 次 |
| Zhaopin (`zhaopin-com`) | 7 次 |
| Zhibojiajia (`zhibojiajia-com`) | 7 次 |
| Zj (`zj-xfyun-cn`) | 7 次 |
| Zhipin (`zhipin-com`) | 7 次 |
| Panjaya (`panjaya-ai`) | 7 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 2 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 2 次 |
| Apifile (`apifile-woozooo-com`) | 15 次 |
| Zlib (`zlib-net`) | 7 次 |
| Doxygen (`doxygen-nl`) | 7 次 |
| Ai-solutions (`ai-solutions-com`) | 7 次 |
| Allatori (`allatori-com`) | 7 次 |
| Dbvis (`dbvis-com`) | 7 次 |
| Exceljava (`exceljava-com`) | 7 次 |
| Itemanalysis (`itemanalysis-com`) | 7 次 |
| Knopflerfish (`knopflerfish-org`) | 7 次 |
| Randelshofer (`randelshofer-ch`) | 7 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 7 次 |
| Singularsys (`singularsys-com`) | 7 次 |
| Voltactivedata (`voltactivedata-com`) | 7 次 |
| Bito (`bito-ai`) | 7 次 |
| Git (`git-blob42-xyz`) | 7 次 |
| Langfuse (`langfuse-com`) | 7 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 7 次 |
| Gofile (`gofile-io`) | 7 次 |
| Paperscope (`paperscope-ai`) | 7 次 |
| Higson (`higson-io`) | 7 次 |
| Quantnet (`quantnet-com`) | 9 次 |
| Privacy (`privacy-qq-com`) | 7 次 |
| Benlester (`benlester-me`) | 7 次 |
| Github-proxy (`github-proxy-com`) | 7 次 |
| Preemptive (`preemptive-com`) | 7 次 |
| Travis-ci (`travis-ci-com`) | 7 次 |
| Gowinston (`gowinston-ai`) | 7 次 |
| Img (`img-yourdomain-com`) | 7 次 |
| Sora (`sora-chatgpt-com`) | 10 次 |
| Nvaccess (`nvaccess-org`) | 7 次 |
| Zhida (`zhida-zhihu-com`) | 7 次 |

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
