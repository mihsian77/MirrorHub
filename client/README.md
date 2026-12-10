# MirrorHub 客户端

MirrorHub 的下载客户端。要解决的问题很具体：国内网络下拉 GitHub 的 Release 和 raw 文件，不想每次都先找能用的加速站。

阶段 1 的核心逻辑和命令行已经跑通；阶段 2 接上了 Android 壳（Compose，minSdk 26）。代码放在 MirrorHub 仓库的 `client/` 下，不单独开仓库。

## 能做什么

- 读 `bootstrap.json`（MirrorHub 的冷启动清单），按延迟排节点
- 按节点的 `url_template` 拼 raw / release 地址，模板没写的按 `{节点}/{原始地址}` 兜底
- 并发测速，只认内容校验通过的节点，不是 HTTP 200 就算
- 下载失败自动换下一个节点，本地有残片时用 Range 续传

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

查的是 `api.github.com`，不走节点池——节点只代理文件，不代理接口。不带 token 每小时只有 60 次，收藏多了会撞限流，界面上可以填一个 token，只存在本机。

## 用法

```
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt link <github-url>
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt probe --bootstrap client/assets/bootstrap.json
java -cp "client/build/mirrorhub-cli.jar:libs/*" io.github.mihsian77.mirrorhub.cli.MainKt download <github-url> -o out.bin --bootstrap client/assets/bootstrap.json
```

`bootstrap.json` 默认读当前目录，也可以用 `--bootstrap` 指定路径。

## 数据从哪来

`client/assets/bootstrap.json` 是从仓库根目录拷过来的冷启动快照。里面只有几条最稳的节点，作用是在连不上 GitHub 时先把 `mirrors.json` 拿下来，不是完整节点列表。

## 不做的事

- 不做 VpnService 全局代理
- 不回写 MirrorHub 的节点数据
- 阶段 1 不引 Gradle，接 Android 壳时再加

## 协议

MIT，见仓库根目录的 LICENSE。
