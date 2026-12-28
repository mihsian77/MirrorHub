# MirrorHub 客户端

MirrorHub 的下载客户端。要解决的问题很具体：国内网络下拉 GitHub 的 Release 和 raw 文件，不想每次都先找能用的加速站。

阶段 1 的核心逻辑和命令行已经跑通；阶段 2 接上了 Android 壳（Compose，minSdk 26）。代码放在 MirrorHub 仓库的 `client/` 下，不单独开仓库。

## 能做什么

- 读 `bootstrap.json`（MirrorHub 的冷启动清单），按延迟排节点
- 按节点的 `url_template` 拼 raw / release 地址，模板没写的按 `{节点}/{原始地址}` 兜底
- 本机测速默认分两段：64 字节内容校验通过后再读 512 KB Range 样本估算吞吐；节点页可开省流测速，只做 64 字节延迟校验并显示峰值流量估算。列表按本机延迟、下载速度或综合推荐（延迟 + 传输耗时）排序。测的是本机到节点的相对快慢，不是宽带测速；吞吐失败只留空速度，不把延迟通过的节点判死
- 测速结果、翻译结果和最近搜索缓存在本机；停止测速会保留已完成的结果
- 后台每 12 小时通过 JobScheduler 尝试刷新节点快照，节点页显示登记状态、上次运行结果与下次时间；登记失败可手动重试
- 应用更新支持启动静默检查（最多每 6 小时一次）和后台 12 小时检查，后台检查与节点快照刷新并行；设置页显示上次检查时间与结果，失败也会保留失败原因。发现新版本后在首页显示横幅并发送通知，同一版本只提醒一次，点击通知直接用现有镜像节点和下载队列加速下载，完成后核对 SHA-256 并拉起系统安装器。旧版本没有后台检查逻辑，需要先手动更新到本版一次
- 节点清单更新启用 Ed25519 验签：内置公钥校验 `mirrors.json` 与远程 `mirrors.sig`，本地缓存也先验签再读；缺少签名或验签失败拒绝采用，保留旧快照或回退安装包内置快照，并在界面提示
- 首页支持粘贴链接，也支持输入作者或项目名做模糊搜索；搜索结果按仓库 / 作者分开，可按语言筛选、按星标或更新时间排序；仓库和作者都支持「加载更多」翻页并按名称去重，已有结果不会因翻页失败被清空
- 版本资产按平台筛选，按本机 ABI 推荐并置顶；Release 与仅 tag 版本、源码包分开显示
- 下载任务进队列，支持暂停、继续、取消、失败批量重试；队列持久化，重启后排队的任务自动继续，运行中的任务转为暂停并保留可续传进度；活动条显示当前节点、速度、进度和剩余时间
- 半成品 `.part` 旁带 `.meta` 元数据，绑定来源 URL、预期 SHA-256、总大小与 ETag；来源、摘要、大小或 ETag 任意一项对不上就丢弃重下，避免同名文件跨版本混拼；续传时校验 `Content-Range`、最终长度与短读，服务端返回 200 忽略 Range 或偏移对不上时从头重下，不会把两段内容拼在一起
- 镜像全部失败后直连 GitHub 公开源兜底；下载前按已知大小做剩余空间预检；支持仅 Wi‑Fi 下载：切到移动网络时暂停当前任务并标记「等待 Wi‑Fi」，连回 Wi‑Fi（或关闭开关）后自动继续，暂停标记随队列持久化
- 首页「设置 / 关于」附页（不新增底栏）展示版本与构建号、Android API / ABI、MIT 许可、第三方组件声明；可检查最新正式发布、查看更新说明、下载更新包并交给系统安装器；「数据与诊断」可查看下载目录、翻译缓存、测速缓存、最近搜索和失败记录占用并逐项清理；清理孤立片段只删除未被队列引用的 `.part` / `.meta` / `.meta.tmp`，队列进度和已完成文件不动；「反馈与提交」支持填写 Bug 或新节点，免登录直发或复制、系统分享；配置从中性服务成对拉取 `feedback.json` 与 `feedback.sig` 并用内置 Ed25519 公钥验签，缺签名或验签失败回退内置配置
- 文件页顶部可切换并发连接数（2 / 4 / 8，默认 4）与仅 Wi‑Fi 下载；文件列表支持多选删除（删除前确认），只删应用内下载目录副本，已导出副本不动
- 诊断摘要只在本机生成，不写日志也不上传；复制前会去掉链接、token/授权头、凭据形态字符串和本地绝对路径，只保留版本、系统、节点/刷新状态、队列与失败原因等排查信息
- 下载前台通知支持暂停、取消，完成后发可点击的完成通知
- 链接识别覆盖 raw、Release 资产、`releases/latest` 与 `releases/tag/{tag}`（打开仓库版本表）、`archive/...` 与 `codeload.github.com` 源码包；`blob` 地址转成 raw 拉取；GitHub 地址的查询串和锚点不参与解析，也不交给镜像节点
- 支持公开 HTTP(S) 直链：粘贴后只连源站，不走镜像节点、不带 GitHub Token；先 `HEAD` 探测大小与续传能力，失败回退 `Range: bytes=0-0`；网页响应直接拒绝，非 HTTP(S) 协议（magnet / ed2k / thunder / ftp 等）给出明确提示
- 直链下载支持单流与最多 4 连接分片（文件不小于 1 MB 且服务器明确支持 Range）、暂停 / 继续 / 取消、ETag 与总长变化重下；不支持 Range 的服务器允许暂停但继续时从头下载，并在开始前说明。重定向最多 5 跳，拒绝跳向本机、局域网、链路本地等地址；识别卡片、队列、文件页和下载凭证只显示 host 与文件名，不显示 query（首页输入框保留用户粘贴的原文，方便修改）
- 支持从系统分享文本里接收 GitHub 链接或 HTTP(S) 直链，直接进入下载或打开仓库/版本列表
- 文件页支持按名字搜索、按分类筛选、按时间 / 名称 / 大小排序；文件可交给其他应用打开、分享或另存，SHA-256 摘要可展开复制，下载凭证可查看、复制和分享；支持多选删除
- 已安装 Obtainium 或 AppManager 时显示对应的外部衔接入口；APK 可用系统安装器打开，安装确认仍由系统弹窗完成，不做静默安装
- 文件页可检查本地 APK：读取 AndroidManifest 与签名证书，显示包名、versionCode / versionName、最低与目标 SDK、权限、原生 ABI、签名方案和证书 SHA-256，不联网、不上传；仓库页有 APK 资产时展示应用详情卡片，检查同仓库已下载 APK 后回填真实包名、权限与签名摘要
- 应用页（已安装与更新中心）：本地登记经 MirrorHub 安装、仓库页登记或手动扫描桌面应用得到的应用；检查关联 GitHub 仓库的最新正式 Release，显示候选 APK 资产，支持跳过版本；下载候选更新后先校验包名、versionCode 递增、单个签名者证书 SHA-256 连续性、最低 API 与本机 ABI，再交给系统安装器确认；启动时静默检查（最多每 6 小时一次）并可手动检查，周期后台更新留待后续版本
- 收藏区分新 tag 与新 Release，显示上次检查时间和已知基线
- 仓库详情原生渲染 README（标题、列表、表格、代码块、引用、折叠块、相对路径图片与 SVG 徽章；图片懒加载并带内存/磁盘缓存，不加载 WebView）；英文简介、仓库描述、README、Release 日志和更新说明可按需调用在线翻译（只发送用户点开的那段文本），译文缓存到本机；失败时给出明确原因并支持重试或转交其他应用
- 单节点内支持多连接 Range 分块：先探 `bytes=0-0`，支持且文件不小于 1 MB 才拆段（App 可选 2 / 4 / 8，默认 4；CLI `--connections` 可调）；分片失败保留已完成分片和 `.part.meta`，换节点后继续；不支持 Range 或已有残片时回退单流
- GitHub 原生登录：优先通过 Custom Tabs（无可用 Custom Tabs 时回退系统浏览器）打开 GitHub 标准 OAuth 网页授权页，带 PKCE 与 state 校验，授权完成后通过自定义回调自动回到应用；支持同步和操作公开星标，access / refresh token 由 Android Keystore 加密保存；授权码换 token 与续期走中性中继，Client Secret 只在服务端，中继不写请求日志、不保存 token。手动 GitHub Token 仍保留在收藏页高级入口，可在设置页一键校验：直连 `api.github.com/user` 显示登录名和剩余 API 额度，401 明确提示无效或过期；Token 仅用于 GitHub API，经 Android Keystore 加密保存
- 下载完成后实算 SHA-256；Release 资产会对照 GitHub 发布的 `digest`，对不上就删掉换节点重下；文件页展示摘要，并可复制/分享下载凭证或复制机器可读的 JSON 凭证
- 节点清单与下载凭证共用 `schema_version` 数据契约；`active-nodes.json`、`mirrors.json`、`bootstrap.json` 当前都是 `1`
- 作者页显示头像、简介和公开仓库信息；英文简介、仓库描述和 Release 日志可按需调用在线翻译（只发送用户点开的那段文本）

## 编译

需要 kotlinc 1.9 和三个 jar：`kotlinx-coroutines-core-jvm`、`kotlinx-serialization-core-jvm`、`kotlinx-serialization-json-jvm`。

```
KOTLINC=/path/to/kotlinc LIBS=/path/to/jars bash client/build.sh
```

产出 `client/build/mirrorhub-cli.jar`。jar 里打进了 Kotlin 运行时，跑的时候还要把 kotlinx 的 jar 放进 classpath。

## 构建 APK

需要 Android SDK（compileSdk 34）、JDK 17 和 Gradle 8.9：

```
cd client
gradle :app:assembleDebug
```

APK 在 `client/app/build/outputs/apk/debug/`。本地没装 SDK 时，直接看 GitHub Actions 的 `Client build` 产物。

## 收藏

收藏分两类，各自查各自的：

- 作者：填 `owner` 或 `github.com/owner`。检查时拉作者名下仓库，创建时间晚于收藏时间、且不是 fork 的，算新项目。
- 项目：填 `owner/repo` 或项目链接。检查时同时看最新 tag 和最新 Release，和上次记下的基线比较，新发布和新 tag 分开标记。

项目第一次收藏会先记下当前 tag 和 Release 当基线，不会把已有的报成新的；作者收藏也是拿收藏时间当基线。

查的是 `api.github.com`。不带 token 时先走支持 api 的镜像节点，全挂再直连；不带 token 每小时只有 60 次，收藏多了会撞限流。填了 token 每小时约 5000 次，且接口只直连 `api.github.com`，不把 Authorization 头交给第三方节点；token 用系统密钥库加密，只存本机，不参与系统备份。

当前版本只展示公开仓库：即使填了 token，搜索结果、作者仓库列表、仓库页和收藏检查都会过滤掉私有/内部仓库；打开私有仓库只会提示不支持，不加载简介、Release 和下载文件，也不会把私有仓库地址交给镜像节点。私有仓库下载不在当前支持范围内。

## 用法

```
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt link <url> [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt probe --bootstrap client/assets/bootstrap.json [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt download <url> -o out.bin --bootstrap client/assets/bootstrap.json [--connections 4] [--sha256 <hex>] [--receipt receipt.json] [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt verify receipt.json [--file out.bin] [--json]
```

`bootstrap.json` 默认读当前目录，也可以用 `--bootstrap` 指定路径；非 GitHub 的 HTTP(S) 直链直接连源站，不需要 bootstrap；直链分片最多 4 连接，`--connections` 超过 4 时按 4 执行。`--json` 输出机器可读结果；`download --receipt` 会落一份包含来源、节点路线、大小和 SHA-256 的凭证（直链凭证只写 host 和文件名，不带 query），`verify` 重新计算本地文件摘要并给出 `ok` / `reason`。

## 数据从哪来

`client/assets/bootstrap.json` 是从仓库根目录拷过来的冷启动快照。里面只有几条最稳的节点，作用是在连不上 GitHub 时先把 `mirrors.json` 拿下来，不是完整节点列表。

## 设置、隐私与诊断

- 设置页在首页标题下方进入，分「关于与隐私」和「数据与诊断」两页；设置页本身叠在首页上，不占底栏。
- 不建账号、不做统计、不上传使用数据；设置与记录只存应用私有目录，Manifest 关闭了系统备份。
- GitHub 原生登录与手动 token 只用于 GitHub API；原生登录授权页直连 `github.com`，授权码换 token / 续期经 HTTPS 发给中性中继 `mirrorhub-feedback.netlify.app`，带 token 的 API 请求只直连 `api.github.com`，不经过加速节点；access / refresh token 与手动 token 都由 Android Keystore 加密保存，不明文落盘。
- 测速与下载会连接镜像节点和 GitHub；HTTP(S) 直链只连接用户粘贴的源站，不会交给镜像节点，也不会带 GitHub token。直链识别卡片、队列、文件页、下载凭证和诊断摘要只显示 host 与文件名，不显示 query；首页输入框保留用户粘贴的原文。带签名的完整链接只保存在本机队列与历史记录里，用于续传和重试。在线翻译只发送用户点开的那段文本（最多 2000 字符）到 MyMemory / Google 翻译。
- 系统分享进来的文本只在本地解析，不整段上传；私有仓库当前不展示、不收藏、不下载。
- 仓库 README 在本地原生渲染，不加载 WebView，也不执行其中的脚本；README 图片/徽章按图片地址从所在域名或镜像节点加载，不携带 GitHub token，远端图片会看到用户网络出口 IP，图片缓存在应用 cache 目录，可由系统清理。
- APK 检查只读取本地下载目录里的安装包（AndroidManifest 与签名证书），不联网、不上传；解析出的包名、版本、权限与签名摘要缓存在应用私有设置中，用于仓库页回填应用详情。
- 应用页只在本机保存登记应用的包名、名称、版本与签名证书；只有点「扫描桌面应用」才通过 launcher queries 读取桌面可见的非系统应用，平时只按包名核对已登记应用。应用清单不上传，不申请 `QUERY_ALL_PACKAGES`，不读取无关应用数据；更新包在拉起系统安装器前会校验包名、版本、签名连续性、最低 API 与本机 ABI，系统确认步骤保持不变。
- 反馈会通过中继创建为项目 Issue；公开仓库中正文、节点地址与可选联系方式对所有人公开，请勿填写密码、token、身份证等敏感信息。
- 本机数据清理入口只清缓存和失败记录；下载目录的孤立片段清理前有二次确认，只删未被队列引用的临时片段。
- 诊断摘要可以复制给排查人员，但只在本机生成，不自动上报；链接、token、授权头和本地绝对路径都已脱敏。

## 不做的事

- 不做 VpnService 全局代理
- 不回写 MirrorHub 的节点数据
- 不静默安装 APK，也不做隐私数据采集

## 协议

MIT，见仓库根目录的 LICENSE。
