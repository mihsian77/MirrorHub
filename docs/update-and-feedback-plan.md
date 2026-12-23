# 在线更新通知与匿名反馈方案

## 1. 目标与边界

这次补两块能力：

1. 应用启动和后台定期检查 GitHub Release，发现新版本后发通知，点通知就能把更新包交给现有下载队列，按镜像节点加速下载、核对 SHA-256，完成后拉起系统安装器。
2. 应用内增加反馈与加速节点提交入口，用户不登录 GitHub 也能发；直连 GitHub 受限时仍能用复制、系统分享或浏览器兜底。

两条边界先说清楚：

- 旧版本（0.3.1 及更早）没有后台轮询代码，远端无法主动叫醒它们，只能手动点「检查更新」。自动检查和通知从安装本版之后开始生效，以后发新版本这些版本会收到提醒。
- 完全免登录写 GitHub Issue 需要一个中继服务持有仓库写权限。中继服务未部署时，客户端保留表单和本地兜底，不会把 token 打进 APK。

## 2. 在线更新

### 2.1 检查时机

- 启动时静默检查：距上次成功检查超过 6 小时才发请求，失败不弹错误。
- 后台定时检查：复用现有 12 小时 `JobScheduler`（节点快照刷新任务），刷新快照前后各跑一次更新检查，失败不影响快照任务结果。
- 手动检查：设置 → 关于 → 应用更新，保留原入口，错误会显示出来。

检查走现有 `GitHubApi.latestAppRelease()`：没填 token 时优先走支持 API 的镜像节点，全挂后直连 `api.github.com`；填了 token 只直连 GitHub，不把凭据交给第三方节点。只接受正式 Release，匹配 `mirrorhub-<version>.apk` 资产。

### 2.2 通知与去重

- 版本比较沿用 `GitHubApi.isNewerVersion`，与设置页显示口径一致。
- 同一版本只通知一次，记录在 SharedPreferences；通知权限未开启时不标记已通知，用户允许权限后再补发。
- 通知渠道 `app_updates`（默认重要度），标题「发现新版本 vX」，正文说明走镜像加速下载、校验后安装。
- 通知点击：带额外参数打开 `MainActivity`，进应用后直接触发更新下载；通知按钮「下载更新」和正文点击行为一致。
- 首页顶部新增更新横幅，显示新版本号、更新包名与大小，提供「加速下载并安装」和「详情」；设置页应用更新区仍可手动检查、查看更新日志。

### 2.3 下载与安装

- 点击下载后复用现有 `downloadAppUpdate()` → `downloadAsset()`：进同一队列，多连接 Range、镜像选路、失败换节点、中断续传、SHA-256 校验都走原路径。
- 下载完成后 `MainViewModel` 根据 `updateInfo.downloadUrl` 识别更新任务，调用 `FileOpener.installApk` 交给系统安装器确认。未知来源安装权限由系统安装器提示，应用不绕过。
- 不在前台服务里偷偷安装，也不使用需要 root 的静默安装。

## 3. 匿名反馈与节点提交

### 3.1 客户端

入口两处：

- 设置页新增第三个页签「反馈与提交」，与「关于与隐私」「数据与诊断」并列。
- 首页底部增加「反馈 / 提交节点」文字入口，直接跳到该页签。

表单字段：

- 类型：问题反馈 / 新节点。
- 标题、正文。
- 新节点类型多一个节点地址输入框（只接受 https 地址，校验主机名，不允许带账号密码）。
- 联系方式可选，不强制；不收集设备唯一标识，只附带版本号、versionCode、Android API、ABI，用于定位问题。

提交路径：

1. 匿名直发：读取仓库根目录 `feedback.json` 里的 `relay_urls`（打开反馈页时通过镜像候选并发拉取，带超时，失败不阻塞界面；通道为空时提交会强制重拉一次），逐个 POST 到中继。成功返回 Issue 链接，可点击查看。
2. 兜底：中继未配置、全挂或返回限流时，保留表单内容，可一键复制完整 Markdown，或调起系统分享，或打开 GitHub 预填 Issue 页面（需要用户自己的 GitHub 登录）。

### 3.2 中继服务

仓库提供 `services/feedback-relay/` Worker 源码和部署说明：

- 接口：`POST /v1/feedback`，只接受 `application/json`。
- 校验：类型白名单、标题长度、正文长度、节点地址 https 与主机格式、蜜罐字段必须为空；请求体上限 64 KB。
- 服务端持有细粒度 GitHub Token（仅 `mihsian77/MirrorHub` 的 Issues 读写），调用 GitHub API 创建 Issue；客户端拿不到 token。
- 返回 `{ok, issue_url}` 或 `{ok:false, error}`，错误信息不泄露上游响应细节。
- 限流：建议在 Cloudflare 控制台给 Worker 路由配置速率限制规则；Worker 自身不保存用户数据，只做字段校验和蜜罐过滤。

为什么不用纯静态方案：GitHub 新建 Issue 必须认证，静态页面或 APK 内嵌 token 都会把写权限暴露出去；中继只保存 Issue 写权限，泄露影响面也限制在仓库 Issue。

### 3.3 部署与生效

部署中继属于外部账号操作，需要仓库维护者自己执行：

1. 在 GitHub 创建 fine-grained PAT：只授权 `mihsian77/MirrorHub`，权限仅 Issues: Read and write。
2. 按 `docs/feedback-relay.md` 部署 Worker，配置 `GITHUB_TOKEN` 和 `GITHUB_REPO`。
3. 把 Worker 地址填入仓库根目录 `feedback.json` 的 `relay_urls` 并提交。
4. 客户端下次打开反馈页会拉到新配置，不需要重新发版。

如果先用国内可直连的反向代理或自建服务，只要实现同一份 `POST /v1/feedback` 契约，同样填进 `relay_urls`；客户端按顺序重试，支持配置多个地址。

## 4. 验证计划

- 单元测试：自动检查节流、版本通知去重、反馈表单校验、Issue 标题/正文生成、中继响应解析。
- 核心库与客户端编译：`bash client/build.sh`、`:app:assembleDebug`、签名 `:app:assembleRelease`。
- 中继：本地 `node` 语法检查与请求校验单测。
- 真机验收（需人工）：通知权限、后台 12 小时任务触发、通知点击后下载并拉起系统安装器；反馈页表单、兜底复制/分享；中继部署后匿名直发。

## 5. 本轮交付范围

- 方案文档、客户端更新检查/通知/横幅、反馈表单与兜底、远端 `feedback.json` 配置读取。
- Worker 源码、部署说明、`feedback.json` 占位与 `.github/ISSUE_TEMPLATE`。
- 对应测试、README 与 0.4.0 版本说明更新、重新构建的签名 APK。
- 不包含：自动部署 Worker、生成或写入 GitHub Token、推送代码、创建 tag/Release。