# MirrorHub Android 客户端

MirrorHub 是一个面向 Android 的轻量开源应用商店与 GitHub 加速客户端：浏览 GitHub 开源项目，原生查看 README，下载并校验 Release APK，在本机登记已安装应用和检查更新，下载与测速复用仓库维护的加速节点池。核心逻辑也可以在命令行运行。

安装包和版本说明见仓库 [Releases](https://github.com/mihsian77/MirrorHub/releases)。

## 功能

### 开源商店与仓库

- 首页提供主题入口、精选仓库、最近更新、已安装/可更新区块、本地合集与收藏；主题入口按 GitHub 限定条件检索仓库。
- 本地合集支持新建、重命名、删除、添加/移除仓库和 JSON 导入导出，数据只保存在本机，不联网同步。
- 仓库页原生渲染 README：标题、列表、任务项、表格、引用、代码块、折叠块、相对图片与 SVG 徽章；不加载 WebView，也不执行 README 中的脚本。图片懒加载并带内存/磁盘缓存。
- 英文简介、仓库描述、README 与 Release 说明可按需在线翻译，只发送用户点开的那段文本，译文缓存在本机。
- 搜索支持仓库/作者区分、语言筛选、星标或更新时间排序和分页加载更多；只展示公开仓库。

### 下载与文件

- 读取 `bootstrap.json`，按本机测速和节点模板拼接 raw / Release 地址；镜像全部失败后直连 GitHub 公开源兜底，直连参与首连竞速。
- 支持 GitHub 链接、Release 资产、源码包、raw / blob、公开 HTTP(S) 直链，以及从系统分享文本进入；直链只连源站，不走镜像节点，也不携带 GitHub Token。
- 支持多连接 Range 分片（App 可选 2 / 4 / 8，默认 4）、暂停/继续/取消、失败重试、下载队列持久化、仅 Wi-Fi 下载与切网暂停；直链分片最多 4 连接。
- 半成品 `.part` 旁附带 `.meta`，绑定来源 URL、预期 SHA-256、总大小与 ETag；续传时校验 `Content-Range`、最终长度与短读，服务端忽略 Range 时从头重下。
- 下载完成后实算 SHA-256，并核对 Release 的 `digest`；对不上就删除重下。文件页支持搜索、排序、多选删除、导出/另存、分享、复制下载凭证/JSON 凭证和系统安装器打开。

### APK 与更新中心

- 文件页可本地检查 APK：读取包名、`versionCode` / `versionName`、最低/目标 SDK、权限、原生 ABI、签名方案与证书 SHA-256；不联网、不上传。
- 仓库页对 APK 资产展示应用详情，可回填同仓库已检查 APK 的包名、版本、权限与签名摘要。
- 应用页登记本机已安装应用（系统安装器、仓库页或手动扫描桌面可见应用），检查关联 GitHub 仓库的最新正式 Release。
- 检查更新时按 ABI、渠道和包名筛选候选 APK；下载后校验包名、`versionCode` 严格递增、单签名者证书连续性、最低 API 与本机 ABI，再交给系统安装器确认。支持跳过版本、启动时静默检查（最多每 6 小时一次）和手动检查。

### GitHub 登录与星标

- 原生登录已接入 GitHub Device Flow：应用向 `github.com` 申请一次性验证码，通过 Custom Tabs（不可用时回退系统浏览器）打开官方验证页，授权后由客户端轮询换取 token；不需要 Client Secret，也不依赖自建回调中继。
- access / refresh token 与手动 Token 设计为经 Android Keystore 加密保存，续期直连 GitHub 官方接口；该链路尚未通过端到端验证。
- 收藏页保留「GitHub token（高级 / 手动）」入口，可在设置页校验；登录后同步与操作公开星标尚未完成真机验收。
- 真机状态：设备码获取、打开官方验证页、到达授权页已验证；点击授权后停在 GitHub sudo 二次认证，令牌交换、登录状态建立、Keystore 存取、refresh 续期、401 强制续期与星标写入仍未验证，登录暂不视为可用功能。

### 隐私与数据

- 不建账号、不做统计、不上传使用数据；设置与记录只存应用私有目录，Manifest 关闭系统备份。
- 带 Token 的 GitHub API 请求只直连 `api.github.com`，不经过镜像节点；直链只连用户粘贴的源站；在线翻译只发送用户点开的那段文本。
- 仓库 README 图片/徽章按图片地址从所在域名或镜像节点加载，不携带 GitHub Token；远端图片会看到用户网络出口 IP，图片缓存在应用 cache。
- 测速与下载会连接镜像节点和 GitHub；直链入口、队列、文件页和下载凭证只显示 host 与文件名，不显示 query（首页输入框保留用户粘贴的原文，方便修改）。
- 诊断摘要只在本机生成，不写日志、不上传；复制前清理链接、token/授权头、凭据形态字符串和本地绝对路径。
- 反馈通过中继创建为项目 Issue；公开仓库中正文、节点地址与可选联系方式对所有人可见，请勿填写密码、token、身份证等敏感信息。

## 构建与测试

### 核心逻辑与 CLI

需要 kotlinc 1.9 和三个 jar：`kotlinx-coroutines-core-jvm`、`kotlinx-serialization-core-jvm`、`kotlinx-serialization-json-jvm`。

```bash
KOTLINC=/path/to/kotlinc LIBS=/path/to/jars bash client/build.sh
```

脚本会编译 core/cli、运行测试并产出 `client/build/mirrorhub-cli.jar`；运行 jar 时仍需把 kotlinx 的三个 jar 放进 classpath。

CLI 入口是 `com.mirrorhub.android.cli.MainKt`：

```bash
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt link <url> [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt probe --bootstrap client/assets/bootstrap.json [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt download <url> -o out.bin --bootstrap client/assets/bootstrap.json [--connections 4] [--sha256 <hex>] [--receipt receipt.json] [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" com.mirrorhub.android.cli.MainKt verify receipt.json [--file out.bin] [--json]
```

`bootstrap.json` 默认读当前目录，也可以用 `--bootstrap` 指定路径；非 GitHub 的 HTTP(S) 直链直接连源站，不需要 bootstrap。`--json` 输出机器可读结果；`download --receipt` 会落一份包含来源、节点路线、大小和 SHA-256 的凭证（直链凭证只写 host 和文件名，不带 query），`verify` 重新计算本地文件摘要并给出 `ok` / `reason`。

### Android 应用

需要 JDK 17 和 Android SDK（compileSdk 34）。项目自带 Gradle Wrapper（Gradle 8.9，与 CI 使用的版本一致），首次运行会下载对应 Gradle 发行包。

```bash
cd client
./gradlew :app:assembleDebug
```

debug APK 在 `client/app/build/outputs/apk/debug/`。构建 release 包需要提供四个环境变量：`MIRRORHUB_RELEASE_STORE_FILE`、`MIRRORHUB_RELEASE_STORE_PASSWORD`、`MIRRORHUB_RELEASE_KEY_ALIAS`、`MIRRORHUB_RELEASE_KEY_PASSWORD`，然后执行 `./gradlew :app:assembleRelease`；签名文件不要提交到仓库。CI 的 `Client build` 工作流会构建 debug APK 并上传构建产物。

## 数据从哪来

`client/assets/bootstrap.json` 是从仓库根目录同步的冷启动快照。里面只有几条最稳的节点，作用是在连不上 GitHub 时先把 `mirrors.json` 拿下来，不是完整节点列表。节点清单与下载凭证共用 `schema_version` 数据契约，当前 `active-nodes.json`、`mirrors.json`、`bootstrap.json` 都是 `1`。

## 不做的事

- 不做 VpnService 全局代理
- 不回写 MirrorHub 的节点数据
- 不静默安装 APK，也不做隐私数据采集
- 当前只支持公开仓库；私有仓库不展示、不收藏、不下载

## 相关文档

- [仓库主页](../README.md)
- [仓库目录约定](../docs/repo-layout.md)
- [反馈中继说明](../docs/feedback-relay.md)

## 协议

MIT，见仓库根目录的 [LICENSE](../LICENSE)。