# MirrorHub

GitHub 加速节点维护仓库：自动发现新节点、自动测速、自动清理失效节点，其他项目远程拉取 JSON 即可接入。

> 🌐 网页版（贴链接直接生成加速地址、浏览节点看板、按仓库拉近期产物）：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **2026-12-09T03:18:10Z**，定时刷新。当前 ✅ **80** 通过校验 / ⚠️ **147** 不稳定 / ⚰️ **5147** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **228 个节点**，4 大分类，榜单内节点均通过内容校验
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
| 1 | 74ms | jsDelivr CDN | - | `cdn.jsdelivr.net` | CDN Raw |
| 2 | 86ms | Edgeone | 1.24 MB/s | `https://edgeone.gh-proxy.org` | 通用代理 |
| 3 | 87ms | V6 | 2.34 MB/s | `https://v6.gh-proxy.org` | 通用代理 |
| 4 | 88ms | V4 | 1.45 MB/s | `https://v4.gh-proxy.org` | 通用代理 |
| 5 | 92ms | Cdn | 1.74 MB/s | `https://cdn.gh-proxy.org` | 通用代理 |
| 6 | 96ms | Axisnow | 1.48 MB/s | `https://axisnow.gh-proxy.org` | 通用代理 |
| 7 | 122ms | Ghp | 1.48 MB/s | `https://ghp.keleyaa.com` | 通用代理 |
| 8 | 123ms | Gp | 1.71 MB/s | `https://gp.871201.xyz` | 通用代理 |
| 9 | 126ms | Cdn | 0.92 MB/s | `https://cdn.gh-proxy.com` | 通用代理 |
| 10 | 126ms | Gh | 1.73 MB/s | `https://gh.198962.xyz` | 通用代理 |
| 11 | 126ms | Github | 1.95 MB/s | `https://github.880824.xyz` | 通用代理 |
| 12 | 127ms | Gh | 1.66 MB/s | `https://gh.996986.xyz` | 通用代理 |
| 13 | 128ms | Edgeone | 0.81 MB/s | `https://edgeone.gh-proxy.com` | 通用代理 |
| 14 | 128ms | Github | 1.7 MB/s | `https://github.788787.xyz` | 通用代理 |
| 15 | 134ms | jsDelivr TestingCF | - | `testingcf.jsdelivr.net` | CDN Raw |
| 16 | 135ms | Github | 1.88 MB/s | `https://github.zzrbk.xyz` | 通用代理 |
| 17 | 137ms | Gh | 1.77 MB/s | `https://gh.404cafe.fun` | 通用代理 |
| 18 | 137ms | Git | 1.92 MB/s | `https://git.951959483.xyz` | 通用代理 |
| 19 | 139ms | Git | 1.62 MB/s | `https://git.820828.xyz` | 通用代理 |
| 20 | 140ms | Hub | 1.62 MB/s | `https://hub.ddayh.com` | 通用代理 |
| 21 | 145ms | Ghproxy | - | `https://ghproxy.imciel.com` | 通用代理 |
| 22 | 145ms | Github | 1.54 MB/s | `https://github.ihnic.com` | 通用代理 |
| 23 | 148ms | jsDelivr GCore | - | `gcore.jsdelivr.net` | CDN Raw |
| 24 | 150ms | Jiashu | 1.71 MB/s | `https://jiashu.1win.eu.org` | 通用代理 |
| 25 | 153ms | Proxy | 1.77 MB/s | `https://proxy.baguoyuyan.com` | 通用代理 |
| 26 | 157ms | Hk | 0.87 MB/s | `https://hk.gh-proxy.com` | 通用代理 |
| 27 | 161ms | Gh | 1.75 MB/s | `https://gh.shiina-rimo.cafe` | 通用代理 |
| 28 | 162ms | GH-Proxy | 1.3 MB/s | `https://gh-proxy.com` | 通用代理 |
| 29 | 162ms | Github | 1.62 MB/s | `https://github.boringhex.top` | 通用代理 |
| 30 | 166ms | Github | 1.03 MB/s | `https://github.1ms.xx.kg` | 通用代理 |
| 31 | 169ms | Github | 1.82 MB/s | `https://github.mlmle.cn` | 通用代理 |
| 32 | 171ms | Github | 1.67 MB/s | `https://github.lsdfxdk.nyc.mn` | 通用代理 |
| 33 | 173ms | GH Monlor | 1.15 MB/s | `https://gh.monlor.com` | 通用代理 |
| 34 | 173ms | Ggg | 1.81 MB/s | `https://ggg.clwap.dpdns.org` | 通用代理 |
| 35 | 175ms | Gh | 1.48 MB/s | `https://gh.chjina.com` | 通用代理 |
| 36 | 180ms | Ghproxy | 1.88 MB/s | `https://ghproxy.xzhouqd.com` | 通用代理 |
| 37 | 187ms | GH-Proxy Org | 1.1 MB/s | `https://gh-proxy.org` | 通用代理 |
| 38 | 190ms | Tvv | 1.12 MB/s | `https://tvv.tw` | 通用代理 |
| 39 | 193ms | Fastfile | 1.05 MB/s | `https://fastfile.asfd.cn` | 通用代理 |
| 40 | 196ms | Gitproxy | 1.99 MB/s | `https://gitproxy.mrhjx.cn` | 通用代理 |
| 41 | 197ms | Gh | 1.82 MB/s | `https://gh.idayer.com` | 通用代理 |
| 42 | 197ms | Ghm | 1.3 MB/s | `https://ghm.078465.xyz` | 通用代理 |
| 43 | 200ms | jsDelivr Fastly | - | `fastly.jsdelivr.net` | CDN Raw |
| 44 | 201ms | FastGit CC | 1.2 MB/s | `https://fastgit.cc` | 通用代理 |
| 45 | 210ms | Gh | 1.2 MB/s | `https://gh.223456.xyz` | 通用代理 |
| 46 | 210ms | Gh | 1.01 MB/s | `https://gh.ddlc.top` | 通用代理 |
| 47 | 213ms | CrashMC CDN | 1.12 MB/s | `https://cdn.crashmc.com` | 通用代理 |
| 48 | 218ms | V6 | 0.71 MB/s | `https://v6.gh-proxy.com` | 通用代理 |
| 49 | 228ms | Github | 1.66 MB/s | `https://github.crdz.eu.org` | 通用代理 |
| 50 | 241ms | Ghproxy | 0.82 MB/s | `https://ghproxy.mirror.skybyte.me` | 通用代理 |
| 51 | 242ms | Getgit | 1.62 MB/s | `https://getgit.love8yun.eu.org` | 通用代理 |
| 52 | 243ms | Cors | 1.23 MB/s | `https://cors.isteed.cc` | 通用代理 |
| 53 | 247ms | Gh-proxy | 1.14 MB/s | `https://gh-proxy.gdpicp.top` | 通用代理 |
| 54 | 299ms | GHFast | 0.69 MB/s | `https://ghfast.top` | 通用代理 |
| 55 | 306ms | Cfkua | 1.18 MB/s | `https://cfkua.wokaotianshi.eu.org` | 通用代理 |
| 56 | 311ms | YYLX Git | 0.41 MB/s | `https://git.yylx.win` | 通用代理 |
| 57 | 313ms | Gh | 0.47 MB/s | `https://gh.noki.icu` | 通用代理 |
| 58 | 320ms | Ghproxy | 0.55 MB/s | `https://ghproxy.stevenzxs.cn` | 通用代理 |
| 59 | 343ms | Gh | 0.46 MB/s | `https://gh.noki.eu.org` | 通用代理 |
| 60 | 367ms | Ghproxy | 0.87 MB/s | `https://ghproxy.sakuramoe.dev` | 通用代理 |
| 61 | 400ms | Hub | 0.34 MB/s | `https://hub.glowp.xyz` | 通用代理 |
| 62 | 472ms | Gh | 0.67 MB/s | `https://gh.39.al` | 通用代理 |
| 63 | 483ms | Gh | 1.69 MB/s | `https://gh.linkseek.net.cn` | 通用代理 |
| 64 | 574ms | GHProxy Net | - | `https://ghproxy.net` | 通用代理 |
| 65 | 591ms | Free | - | `https://free.cn.eu.org` | 通用代理 |
| 66 | 594ms | jsDelivr OriginFastly | - | `originfastly.jsdelivr.net` | CDN Raw |
| 67 | 607ms | Github | 0.49 MB/s | `https://github.xxlab.tech` | 通用代理 |
| 68 | 653ms | KKGitHub | - | `https://kkgithub.com` | 网页镜像 |
| 69 | 725ms | Gh | 0.61 MB/s | `https://gh.sixyin.com` | 通用代理 |
| 70 | 756ms | Ghproxy | 0.33 MB/s | `https://ghproxy.053000.xyz` | 通用代理 |
| 71 | 796ms | Sina | 1.24 MB/s | `https://sina.dev` | 通用代理 |
| 72 | 827ms | GHFile Geekertao | 0.16 MB/s | `https://ghfile.geekertao.top` | 通用代理 |
| 73 | 861ms | Gh | 0.4 MB/s | `https://gh.dpik.top` | 通用代理 |
| 74 | 864ms | Ednovas Mirror | 0.2 MB/s | `https://github.ednovas.xyz` | 通用代理 |
| 75 | 1020ms | Git | 0.38 MB/s | `https://git.669966.xyz` | 通用代理 |
| 76 | 1048ms | G | 0.23 MB/s | `https://g.blfrp.cn` | 通用代理 |
| 77 | 1180ms | Gitproxy | 0.15 MB/s | `https://gitproxy.127731.xyz` | 通用代理 |
| 78 | 1272ms | Wget | 0.02 MB/s | `https://wget.la` | 通用代理 |
| 79 | 3441ms | GHProxy MonkeyRay | 0.08 MB/s | `https://ghproxy.monkeyray.net` | 通用代理 |
| 80 | 3522ms | GH Nxnow | 0.03 MB/s | `https://gh.nxnow.top` | 通用代理 |
| 81 | 6516ms | Proxy | 0.04 MB/s | `https://proxy.yaoyaoling.net` | 通用代理 |


### ⚠️ 不稳定节点（147 个）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
| GitClone (`gitclone-com`) | 10 次 |
| Gh (`gh-padao-fun`) | 9 次 |
| Git (`git-tangbai-cc`) | 11 次 |
| Github (`github-cnxiaobai-com`) | 4 次 |
| Kenyu (`kenyu-ggff-net`) | 17 次 |
| Yourdomain (`yourdomain-com`) | 21 次 |
| Atomgit (`atomgit-com`) | 21 次 |
| Semantic-release (`semantic-release-gitbook-io`) | 21 次 |
| Proxy (`proxy-vvvv-ee`) | 1 次 |
| Mimo (`mimo-mi-com`) | 21 次 |
| Terranor (`terranor-no`) | 21 次 |
| Manual (`manual-getsurfboard-com`) | 21 次 |
| Code (`code-leez-tech`) | 25 次 |
| Fastgpt (`fastgpt-leez-tech`) | 24 次 |
| Status (`status-leez-tech`) | 25 次 |
| Ark (`ark-intel-com`) | 27 次 |
| Gitcode (`gitcode-com`) | 21 次 |
| Ccgather (`ccgather-com`) | 21 次 |
| Demo-public (`demo-public-dev-scalebase-io`) | 21 次 |
| Demo (`demo-whodb-com`) | 21 次 |
| Hevolve (`hevolve-ai`) | 21 次 |
| Internhack (`internhack-xyz`) | 21 次 |
| Local-mcp (`local-mcp-com`) | 21 次 |
| Memstack (`memstack-pro`) | 21 次 |
| Os (`os-ryo-lu`) | 21 次 |
| Sprite (`sprite-gorest-ai`) | 21 次 |
| Caiji (`caiji-cyou`) | 21 次 |
| Console (`console-cloud-tencent-com`) | 21 次 |
| Sonarcloud (`sonarcloud-io`) | 21 次 |
| Electronforge (`electronforge-io`) | 21 次 |
| Provider (`provider-com`) | 21 次 |
| Console (`console-tencentcloud-com`) | 21 次 |
| Doc (`doc-libsodium-org`) | 21 次 |
| Github (`github-dpik-top`) | 2 次 |
| Ghproxy (`ghproxy-vip`) | 2 次 |
| Cs (`cs-waikato-ac-nz`) | 21 次 |
| Db (`db-jodd-org`) | 21 次 |
| Developer (`developer-jdcloud-com`) | 21 次 |
| Docs (`docs-chartsql-com`) | 21 次 |
| Lagarto (`lagarto-jodd-org`) | 21 次 |
| Lkkushan (`lkkushan-gitbook-io`) | 21 次 |
| Maplesoft (`maplesoft-com`) | 21 次 |
| Oci-pronghorn (`oci-pronghorn-gitbook-io`) | 21 次 |
| Petite (`petite-jodd-org`) | 21 次 |
| Primeton (`primeton-com`) | 21 次 |
| Props (`props-jodd-org`) | 21 次 |
| Proxetta (`proxetta-jodd-org`) | 21 次 |
| Pulse-commerce (`pulse-commerce-com`) | 21 次 |
| Wiki (`wiki-wocommunity-org`) | 21 次 |
| Chatgpt (`chatgpt-com`) | 21 次 |
| Jwebmp (`jwebmp-com`) | 21 次 |
| Ghproxy (`ghproxy-it`) | 4 次 |
| 4kf9kfxujfhg2 (`4kf9kfxujfhg2-space-mcode-cn`) | 21 次 |
| Ngrok (`ngrok-com`) | 21 次 |
| R (`r-jina-ai`) | 20 次 |
| Aov (`aov-cc`) | 21 次 |
| Opencv (`opencv-org`) | 21 次 |
| Xget (`xget-xi-xu-me`) | 21 次 |
| 53kf (`53kf-com`) | 21 次 |
| Agent (`agent-xfyun-cn`) | 21 次 |
| Agents (`agents-baidu-com`) | 21 次 |
| Aidaxue (`aidaxue-com`) | 21 次 |
| Aigc (`aigc-baidu-com`) | 21 次 |
| Biaodaren (`biaodaren-manaont-com`) | 21 次 |
| Boomy (`boomy-com`) | 21 次 |
| Chanjing (`chanjing-cc`) | 21 次 |
| Chat (`chat-openai-com`) | 21 次 |
| Chatglm (`chatglm-cn`) | 21 次 |
| Claid (`claid-ai`) | 21 次 |
| Class (`class-hujiang-com`) | 21 次 |
| Danjuanapp (`danjuanapp-com`) | 21 次 |
| Data (`data-xiguaji-com`) | 21 次 |
| Designer (`designer-microsoft-com`) | 21 次 |
| Dezgo (`dezgo-com`) | 21 次 |
| Digen (`digen-ai`) | 21 次 |
| Docmee (`docmee-cn`) | 21 次 |
| Douchacha (`douchacha-com`) | 21 次 |
| Eudic (`eudic-net`) | 23 次 |
| Fanyi (`fanyi-xfyun-cn`) | 21 次 |
| Fanyi (`fanyi-youdao-com`) | 21 次 |
| Flowus (`flowus-cn`) | 21 次 |
| Hiecho (`hiecho-youdao-com`) | 21 次 |
| Icourse163 (`icourse163-org`) | 21 次 |
| Koyfin (`koyfin-com`) | 21 次 |
| Langgpt (`langgpt-ai`) | 21 次 |
| Maas (`maas-xfyun-cn`) | 21 次 |
| Miocai (`miocai-com`) | 21 次 |
| N (`n-cn`) | 21 次 |
| One (`one-alimama-com`) | 21 次 |
| Pdf365 (`pdf365-cn`) | 21 次 |
| Polyv (`polyv-net`) | 21 次 |
| Ppt (`ppt-101-com`) | 21 次 |
| Publer (`publer-com`) | 21 次 |
| Qian-gua (`qian-gua-com`) | 21 次 |
| Reamaze (`reamaze-com`) | 21 次 |
| Seekout (`seekout-com`) | 21 次 |
| Sinoclick (`sinoclick-com`) | 21 次 |
| Stepfun (`stepfun-com`) | 21 次 |
| Tools (`tools-pdf24-org`) | 21 次 |
| Tubebuddy (`tubebuddy-com`) | 21 次 |
| Web (`web-baimiaoapp-com`) | 21 次 |
| Wrd (`wrd-cn`) | 21 次 |
| Wxb (`wxb-com`) | 21 次 |
| Xd (`xd-newrank-cn`) | 21 次 |
| Xiaohuazhuo (`xiaohuazhuo-com`) | 21 次 |
| Xiaoi (`xiaoi-com`) | 21 次 |
| Xinghuo (`xinghuo-xfyun-cn`) | 21 次 |
| Yuanqi (`yuanqi-tencent-com`) | 21 次 |
| Yunzhiai (`yunzhiai-cn`) | 22 次 |
| Zhaopin (`zhaopin-com`) | 21 次 |
| Zhibojiajia (`zhibojiajia-com`) | 21 次 |
| Zj (`zj-xfyun-cn`) | 21 次 |
| Zhipin (`zhipin-com`) | 21 次 |
| Panjaya (`panjaya-ai`) | 21 次 |
| Github-proxy (`github-proxy-memory-echoes-cn`) | 2 次 |
| Ghproxy (`ghproxy-cxkpro-top`) | 2 次 |
| Zlib (`zlib-net`) | 21 次 |
| Doxygen (`doxygen-nl`) | 21 次 |
| Ai-solutions (`ai-solutions-com`) | 21 次 |
| Allatori (`allatori-com`) | 21 次 |
| Dbvis (`dbvis-com`) | 21 次 |
| Exceljava (`exceljava-com`) | 21 次 |
| Itemanalysis (`itemanalysis-com`) | 21 次 |
| Knopflerfish (`knopflerfish-org`) | 21 次 |
| Randelshofer (`randelshofer-ch`) | 21 次 |
| Richardsonsoftware (`richardsonsoftware-com`) | 21 次 |
| Singularsys (`singularsys-com`) | 21 次 |
| Voltactivedata (`voltactivedata-com`) | 21 次 |
| Bito (`bito-ai`) | 21 次 |
| Git (`git-blob42-xyz`) | 21 次 |
| Langfuse (`langfuse-com`) | 21 次 |
| Festive-clam-15f (`festive-clam-15f-notion-site`) | 21 次 |
| Gofile (`gofile-io`) | 21 次 |
| Paperscope (`paperscope-ai`) | 21 次 |
| Higson (`higson-io`) | 21 次 |
| Quantnet (`quantnet-com`) | 23 次 |
| Proxy (`proxy-gitwarp-top`) | 1 次 |
| Privacy (`privacy-qq-com`) | 21 次 |
| Benlester (`benlester-me`) | 21 次 |
| Github-proxy (`github-proxy-com`) | 21 次 |
| Preemptive (`preemptive-com`) | 21 次 |
| Travis-ci (`travis-ci-com`) | 21 次 |
| Gowinston (`gowinston-ai`) | 21 次 |
| Img (`img-yourdomain-com`) | 21 次 |
| Sora (`sora-chatgpt-com`) | 24 次 |
| Nvaccess (`nvaccess-org`) | 21 次 |
| Zhida (`zhida-zhihu-com`) | 21 次 |

## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
| `universal_proxy` | 221 | 通用，支持 release/archive/blob/raw/clone |
| `web_mirror` | 1 | GitHub 网页完整镜像，可直接浏览 |
| `clone_specialized` | 1 | 仅 git clone 加速 |
| `cdn_raw` | 5 | CDN 加速，仅 raw/blob 小文件 |
| **合计** | **228** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（5147 个）。

## 快速接入

### 1. 拉取配置

连 GitHub raw 都打不开的环境，先拿 `bootstrap.json`（几 KB，只放最稳的几条通用代理）：
用它里面的节点拼 `fetch_path` 去拉完整清单，全挂再退回你自己打包时内置的快照。

```
冷启动用:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/bootstrap.json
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

## 接入项目

使用 MirrorHub 数据的项目列在这里。接入后请在设置或关于页显示 `attribution_text`，
提 PR 把项目加进表里即可。

| 项目 | 用途 |
|------|------|
| EmuHub-CN | Android 端 Winlator/Wine 组件客户端，拉 `active-nodes.json` 做下载加速与节点轮换 |

## 自动维护机制

```
定时跑（GitHub Actions；schedule 在平台高峰期会延迟甚至丢弃触发，实际间隔看 status.json 的 checked_at）:
  1. 同步节点 ← 从来源仓库拉取 + Code Search 发现新域名
  2. 测速所有节点（含待验证的）← 并发测 raw+release，比对返回内容；校验通过的再补测 clone / api
  3. 更新状态:
     - 新节点测速成功 → 自动加入 nodes.json
     - 连续失败 → 标记 unstable，接入项目自动过滤
     - 内容校验连错两轮 → 直接退役进 graveyard（落地页伪装不必等网络超时）
     - 网络类连续失败多轮 → 移入 graveyard
     - 不稳定节点测速成功 → 恢复 online
  4. 自动重新生成本 README（节点排行实时更新）、active-nodes、mirrors、bootstrap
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
