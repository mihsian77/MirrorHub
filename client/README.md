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
