# MirrorHub

GitHub 加速节点维护仓库：自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址、浏览节点看板、按仓库拉近期产物）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-07T07:14:08Z**，定时刷新。当前 ✅ **80** 通过校验 / ⚠️ **150** 不稳定 / ⚰️ **5043** 已失效归档。页面会提示数据是否已经陈旧。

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
| 1 | 69ms | V6 | 3.73 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 2 | 72ms | Edgeone | 3.68 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 3 | 80ms | Axisnow | 4.62 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 4 | 81ms | V4 | 5.9 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 5 | 82ms | Cdn | 4.96 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 6 | 96ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 7 | 107ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 8 | 108ms | Git | 2.56 MB/s | `https://git.820828.xyz` | 通用代理 |
| 9 | 108ms | Github | 2.69 MB/s | `https://github.788787.xyz` | 通用代理 |
| 10 | 108ms | Github | 3.1 MB/s | `https://github.880824.xyz` | 通用代理 |
| 11 | 110ms | Gh | 3.66 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 12 | 112ms | Github | 3.05 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 13 | 113ms | Gh | 3.69 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 14 | 113ms | Ghp | 3.27 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 15 | 113ms | Gp | 1.84 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 16 | 113ms | Hub | 4.06 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 17 | 115ms | Edgeone | 3.92 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 18 | 116ms | Cdn | 2.42 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 19 | 116ms | Gh | 2.47 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 20 | 117ms | Git | 3.16 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 21 | 119ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 22 | 126ms | Github | 3.04 MB/s | `https://github.ihnic.com` | 通用代理 |
| 23 | 128ms | Github | 3.13 MB/s | `https://github.boringhex.top` | 通用代理 |
| 24 | 130ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 25 | 131ms | Tvv | 1.89 MB/s | `https://tvv.tw` | 通用代理 |
| 26 | 132ms | Proxy | 2.76 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 27 | 136ms | Hk | 2.39 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 28 | 137ms | Github | 2.99 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 29 | 143ms | Ghproxy | 4.0 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 30 | 146ms | Gh-proxy | 2.96 MB/s | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 31 | 146ms | Jiashu | 2.52 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 32 | 148ms | Gh | 2.25 MB/s | `https://gh.chjina.com` | 通用代理 |
| 33 | 151ms | Github | 3.25 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 34 | 154ms | GH Monlor | 2.65 MB/s | `https://gh.monlor.com` | 通用代理 |
| 35 | 156ms | Github | 3.14 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 36 | 157ms | GH-Proxy | 1.52 MB/s | `https://gh-proxy.com` | 通用代理 |
| 37 | 157ms | Github | 3.79 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 38 | 160ms | Ggg | 2.73 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 39 | 161ms | V6 | 3.58 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 40 | 172ms | Gh | 2.58 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 41 | 173ms | GH-Proxy Org | 1.6 MB/s | `https://gh-proxy.org` | 通用代理 |
| 42 | 178ms | FastGit CC | 1.08 MB/s | `https://fastgit.cc` | 通用代理 |
| 43 | 183ms | CrashMC CDN | 1.96 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 44 | 185ms | Fastfile | 1.41 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 45 | 189ms | Getgit | 3.1 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 46 | 194ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 47 | 200ms | Gh | 1.64 MB/s | `https://gh.idayer.com` | 通用代理 |
| 48 | 208ms | Cors | 3.03 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 49 | 210ms | Gh | 1.96 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 50 | 210ms | Ghm | 1.5 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 51 | 222ms | Ghproxy | 0.36 MB/s | `https://ghproxy.vip` | 通用代理 |
| 52 | 240ms | Ghproxy | 2.05 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 53 | 255ms | Cfkua | 2.3 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 54 | 255ms | Proxy | 2.78 MB/s | `https://proxy.gitwarp.top` | 通用代理 |
| 55 | 276ms | YYLX Git | 0.71 MB/s | `https://git.yylx.win` | 通用代理 |
| 56 | 298ms | Gh | 0.51 MB/s | `https://gh.noki.icu` | 通用代理 |
| 57 | 300ms | GHFast | 0.89 MB/s | `https://ghfast.top` | 通用代理 |
| 58 | 314ms | Proxy | - | `https://proxy.vvvv.ee` | 通用代理 |
| 59 | 339ms | Ghproxy | 0.5 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 60 | 347ms | Gh | 0.56 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 61 | 358ms | Ghproxy | 0.7 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 62 | 401ms | Hub | 0.28 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 63 | 448ms | Gh | 1.29 MB/s | `https://gh.39.al` | 通用代理 |
| 64 | 474ms | Gh | 0.92 MB/s | `https://gh.dpik.top` | 通用代理 |
| 65 | 529ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 66 | 576ms | GHProxy Net | - | `https://ghproxy.net` | 通用代理 |
| 67 | 586ms | Github | 0.4 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 68 | 596ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 69 | 634ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 70 | 640ms | GHFile Geekertao | 0.76 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 71 | 659ms | Gh | 0.59 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 72 | 728ms | Ghproxy | 0.42 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 73 | 798ms | Sina | 3.22 MB/s | `https://sina.dev` | 通用代理 |
| 74 | 807ms | Ednovas Mirror | 0.63 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 75 | 1035ms | Git | 0.31 MB/s | `https://git.669966.xyz` | 通用代理 |
| 76 | 1250ms | Gitproxy | 0.55 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 77 | 1252ms | G | 0.19 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 78 | 1416ms | Wget | 0.03 MB/s | `https://wget.la` | 通用代理 |
| 79 | 3551ms | GHProxy MonkeyRay | 0.08 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 80 | 3554ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 81 | 6820ms | Proxy | 0.02 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（150 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GitClone (`gitclone-com`) | 7 次 |
| Gh (`gh-padao-fun`) | 6 次 |
| Git (`git-tangbai-cc`) | 8 次 |
| Github (`github-cnxiaobai-com`) | 1 次 |
| Kenyu (`kenyu-ggff-net`) | 14 次 |
| Yourdomain (`yourdomain-com`) | 18 次 |
| Atomgit (`atomgit-com`) | 18 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 18 次 |
| Mimo (`mimo-mi-com`) | 18 次 |
| Terranor (`terranor-no`) | 18 次 |
| Manual (`manual-getsurfboard-com`) | 18 次 |
| Code (`code-leez-tech`) | 22 次 |
| Fastgpt (`fastgpt-leez-tech`) | 21 次 |
| Status (`status-leez-tech`) | 22 次 |
| Ark (`ark-intel-com`) | 24 次 |
| Gitcode (`gitcode-com`) | 18 次 |
| Ccgather (`ccgather-com`) | 18 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 18 次 |
| Demo (`demo-whodb-com`) | 18 次 |
| Hevolve (`hevolve-ai`) | 18 次 |
| Internhack (`internhack-xyz`) | 18 次 |
| Local-mcp (`local-mcp-com`) | 18 次 |
| Memstack (`memstack-pro`) | 18 次 |
| Os (`os-ryo-lu`) | 18 次 |
| Sprite (`sprite-gorest-ai`) | 18 次 |
| Caiji (`caiji-cyou`) | 18 次 |
| Console (`console-cloud-tencent-com`) | 18 次 |
| Sonarcloud (`sonarcloud-io`) | 18 次 |
| Electronforge (`electronforge-io`) | 18 次 |
| Provider (`provider-com`) | 18 次 |
| Tcl (`tcl-tk`) | 25 次 |
| Console (`console-tencentcloud-com`) | 18 次 |
| Doc (`doc-libsodium-org`) | 18 次 |
| Gh (`gh-ddlc-top`) | 8 次 |
| Github (`github-dpik-top`) | 8 次 |
| Cs (`cs-waikato-ac-nz`) | 18 次 |
| Db (`db-jodd-org`) | 18 次 |
| Developer (`developer-jdcloud-com`) | 18 次 |
| Docs (`docs-chartsql-com`) | 18 次 |
| Lagarto (`lagarto-jodd-org`) | 18 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 18 次 |
| Maplesoft (`maplesoft-com`) | 18 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 18 次 |
| Petite (`petite-jodd-org`) | 18 次 |
| Primeton (`primeton-com`) | 18 次 |
| Props (`props-jodd-org`) | 18 次 |
| Proxetta (`proxetta-jodd-org`) | 18 次 |
| Pulse-commerce (`pulse-commerce-com`) | 18 次 |
| Wiki (`wiki-wocommunity-org`) | 18 次 |
| Chatgpt (`chatgpt-com`) | 18 次 |
| Jwebmp (`jwebmp-com`) | 18 次 |
| Ghproxy (`ghproxy-it`) | 1 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 18 次 |
| Ngrok (`ngrok-com`) | 18 次 |
| R (`r-jina-ai`) | 17 次 |
| Aov (`aov-cc`) | 18 次 |
| Opencv (`opencv-org`) | 18 次 |
| Xget (`xget-xi-xu-me`) | 18 次 |
| 53kf (`53kf-com`) | 18 次 |
| Agent (`agent-xfyun-cn`) | 18 次 |
| Agents (`agents-baidu-com`) | 18 次 |
| Aidaxue (`aidaxue-com`) | 18 次 |
| Aigc (`aigc-baidu-com`) | 18 次 |
| Biaodaren (`biaodaren-manaont-com`) | 18 次 |
| Boomy (`boomy-com`) | 18 次 |
| Chanjing (`chanjing-cc`) | 18 次 |
| Chat (`chat-openai-com`) | 18 次 |
| Chatglm (`chatglm-cn`) | 18 次 |
| Claid (`claid-ai`) | 18 次 |
| Class (`class-hujiang-com`) | 18 次 |
| Danjuanapp (`danjuanapp-com`) | 18 次 |
| Data (`data-xiguaji-com`) | 18 次 |
| Designer (`designer-microsoft-com`) | 18 次 |
| Dezgo (`dezgo-com`) | 18 次 |
| Digen (`digen-ai`) | 18 次 |
| Docmee (`docmee-cn`) | 18 次 |
| Douchacha (`douchacha-com`) | 18 次 |
| Eudic (`eudic-net`) | 20 次 |
| Fanyi (`fanyi-xfyun-cn`) | 18 次 |
| Fanyi (`fanyi-youdao-com`) | 18 次 |
| Flowus (`flowus-cn`) | 18 次 |
| Genmo (`genmo-ai`) | 27 次 |
| Hiecho (`hiecho-youdao-com`) | 18 次 |
| Icourse163 (`icourse163-org`) | 18 次 |
| Koyfin (`koyfin-com`) | 18 次 |
| Langgpt (`langgpt-ai`) | 18 次 |
| Maas (`maas-xfyun-cn`) | 18 次 |
| Miocai (`miocai-com`) | 18 次 |
| Mixo (`mixo-io`) | 27 次 |
| N (`n-cn`) | 18 次 |
| One (`one-alimama-com`) | 18 次 |
| Pdf365 (`pdf365-cn`) | 18 次 |
| Polyv (`polyv-net`) | 18 次 |
| Ppt (`ppt-101-com`) | 18 次 |
| Publer (`publer-com`) | 18 次 |
| Qian-gua (`qian-gua-com`) | 18 次 |
| Reamaze (`reamaze-com`) | 18 次 |
| Seekout (`seekout-com`) | 18 次 |
| Sinoclick (`sinoclick-com`) | 18 次 |
| Stepfun (`stepfun-com`) | 18 次 |
| Tools (`tools-pdf24-org`) | 18 次 |
| Tubebuddy (`tubebuddy-com`) | 18 次 |
| Web (`web-baimiaoapp-com`) | 18 次 |
| Wrd (`wrd-cn`) | 18 次 |
| Wxb (`wxb-com`) | 18 次 |
| Xd (`xd-newrank-cn`) | 18 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 18 次 |
| Xiaoi (`xiaoi-com`) | 18 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 18 次 |
| Yuanqi (`yuanqi-tencent-com`) | 18 次 |
| Yunzhiai (`yunzhiai-cn`) | 19 次 |
| Zhaopin (`zhaopin-com`) | 18 次 |
| Zhibojiajia (`zhibojiajia-com`) | 18 次 |
| Zj (`zj-xfyun-cn`) | 18 次 |
| Zhipin (`zhipin-com`) | 18 次 |
| Panjaya (`panjaya-ai`) | 18 次 |
| Gitproxy (`gitproxy-mrhjx-cn`) | 8 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 8 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 8 次 |
| Apifile (`apifile-woozooo-com`) | 26 次 |
| Zlib (`zlib-net`) | 18 次 |
| Doxygen (`doxygen-nl`) | 18 次 |
| Ai-solutions (`ai-solutions-com`) | 18 次 |
| Allatori (`allatori-com`) | 18 次 |
| Dbvis (`dbvis-com`) | 18 次 |
| Exceljava (`exceljava-com`) | 18 次 |
| Itemanalysis (`itemanalysis-com`) | 18 次 |
| Knopflerfish (`knopflerfish-org`) | 18 次 |
| Randelshofer (`randelshofer-ch`) | 18 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 18 次 |
| Singularsys (`singularsys-com`) | 18 次 |
| Voltactivedata (`voltactivedata-com`) | 18 次 |
| Bito (`bito-ai`) | 18 次 |
| Git (`git-blob42-xyz`) | 18 次 |
| Langfuse (`langfuse-com`) | 18 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 18 次 |
| Gofile (`gofile-io`) | 18 次 |
| Paperscope (`paperscope-ai`) | 18 次 |
| Higson (`higson-io`) | 18 次 |
| Quantnet (`quantnet-com`) | 20 次 |
| Privacy (`privacy-qq-com`) | 18 次 |
| Benlester (`benlester-me`) | 18 次 |
| Github-proxy (`github-proxy-com`) | 18 次 |
| Preemptive (`preemptive-com`) | 18 次 |
| Travis-ci (`travis-ci-com`) | 18 次 |
| Gowinston (`gowinston-ai`) | 18 次 |
| Img (`img-yourdomain-com`) | 18 次 |
| Sora (`sora-chatgpt-com`) | 21 次 |
| Nvaccess (`nvaccess-org`) | 18 次 |
| Zhida (`zhida-zhihu-com`) | 18 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 224 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **231** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5043 个）。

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
