# MirrorHub 客户端

MirrorHub 的下载客户端。要解决的问题很具体：国内网络下拉 GitHub 的 Release 和 raw 文件，不想每次都先找能用的加速站。

阶段 1 的核心逻辑和命令行已经跑通；阶段 2 接上了 Android 壳（Compose，minSdk 26）。代码放在 MirrorHub 仓库的 `client/` 下，不单独开仓库。

## 能做什么

- 读 `bootstrap.json`（MirrorHub 的冷启动清单），按延迟排节点
- 按节点的 `url_template` 拼 raw / release 地址，模板没写的按 `{节点}/{原始地址}` 兜底
- 并发测速，只认内容校验通过的节点，不是 HTTP 200 就算
- 下载失败自动换下一个节点，本地有残片时用 Range 续传
- 单节点内支持多连接 Range 分块：先探 `bytes=0-0`，支持且文件不小于 1 MB 才拆 4 段（CLI 默认 4，`--connections` 可调）；不支持 Range 或已有残片时回退单流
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
- 项目：填 `owner/repo` 或项目链接。检查时拉最新 tag，和上次记下的不一样就算有新发布。

项目第一次收藏会先记下当前 tag 当基线，不会把已有的报成新的；作者收藏也是拿收藏时间当基线。

查的是 `api.github.com`。不带 token 时先走支持 api 的镜像节点，全挂再直连；不带 token 每小时只有 60 次，收藏多了会撞限流。填了 token 每小时约 5000 次，且接口只直连 `api.github.com`，不把 Authorization 头交给第三方节点；token 用系统密钥库加密，只存本机，不参与系统备份。

## 用法

```
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt link <github-url> [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt probe --bootstrap client/assets/bootstrap.json [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt download <github-url> -o out.bin --bootstrap client/assets/bootstrap.json [--connections 4] [--sha256 <hex>] [--receipt receipt.json] [--json]
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt verify receipt.json [--file out.bin] [--json]
```

`bootstrap.json` 默认读当前目录，也可以用 `--bootstrap` 指定路径。`--json` 输出机器可读结果；`download --receipt` 会落一份包含 URL、节点路线、大小和 SHA-256 的凭证，`verify` 重新计算本地文件摘要并给出 `ok` / `reason`。

## 数据从哪来

`client/assets/bootstrap.json` 是从仓库根目录拷过来的冷启动快照。里面只有几条最稳的节点，作用是在连不上 GitHub 时先把 `mirrors.json` 拿下来，不是完整节点列表。

## 不做的事

- 不做 VpnService 全局代理
- 不回写 MirrorHub 的节点数据
- 阶段 1 不引 Gradle，接 Android 壳时再加

## 协议

MIT，见仓库根目录的 LICENSE。
