package com.mirrorhub.android

private fun fixtureAsset(name: String) = GitHubApi.ReleaseAsset(name, 1_000, "https://example.com/$name", null)

private fun fixtureRelease(tag: String, vararg names: String) = GitHubApi.VersionEntry(
    tag = tag,
    fromRelease = true,
    publishedAt = "2026-12-20T00:00:00Z",
    prerelease = false,
    notes = null,
    assets = names.map(::fixtureAsset),
    sourceZip = "",
    sourceTar = "",
    releaseUrl = "https://github.com/o/r/releases/tag/$tag",
)

/** 真实 Release 资产名回归：ABI 别名、渠道识别、包名筛选与顺序无关性。 */
internal fun runAppUpdateFixtureTests() {
    // ABI 别名：LocalSend 的 arm32v7/arm64v8/x64 与 google-play 渠道
    eq("fixture.abi.arm32v7", "armv7", AssetGroup.abiOf("LocalSend-1.19.1-android-arm32v7.apk"))
    eq("fixture.abi.arm64v8", "arm64", AssetGroup.abiOf("LocalSend-1.19.1-android-arm64v8.apk"))
    eq("fixture.abi.x64", "x64", AssetGroup.abiOf("LocalSend-1.19.1-android-x64.apk"))
    eq("fixture.abi.googleplay", null, AssetGroup.abiOf("LocalSend-1.19.1-android-google-play.apk"))
    eq("fixture.abi.aarch64", "arm64", AssetGroup.abiOf("app-aarch64.apk"))
    eq("fixture.abi.armeabi", "armv7", AssetGroup.abiOf("app-armeabi-v7a.apk"))
    eq("fixture.abi.x86dash64", "x64", AssetGroup.abiOf("app-x86-64.apk"))
    eq("fixture.abi.linux64", null, AssetGroup.abiOf("tool-linux64.tar.gz"))
    eq("fixture.abi.normalize.arm32v7", "armv7", AppUpdatePolicy.normalizeAbi("arm32v7"))

    // 渠道识别
    eq("fixture.channel.debug", "debug", AssetGroup.channelOf("app-debug.apk"))
    eq("fixture.channel.fdroid", "fdroid", AssetGroup.channelOf("app-release-fdroid.apk"))
    eq("fixture.channel.release", "release", AssetGroup.channelOf("app-release-universal.apk"))
    eq("fixture.channel.default", "default", AssetGroup.channelOf("Magisk-v31.1.apk"))
    eq("fixture.channel.gplay", "gplay", AssetGroup.channelOf("nextcloud-files-gplay-350010190.apk"))
    eq("fixture.channel.huawei", "huawei", AssetGroup.channelOf("nextcloud-files-huawei-350010190.apk"))
    eq("fixture.channel.termux.debug", "debug", AssetGroup.channelOf("termux-app_v0.118.3+github-debug_arm64-v8a.apk"))

    // LocalSend 4 包：按设备 ABI 选，不依赖资产顺序
    val localSend = fixtureRelease(
        "v1.19.1",
        "LocalSend-1.19.1-android-google-play.apk",
        "LocalSend-1.19.1-android-x64.apk",
        "LocalSend-1.19.1-android-arm32v7.apk",
        "LocalSend-1.19.1-android-arm64v8.apk",
    )
    val localSendArm64 = AppUpdatePolicy.pickCandidate(
        listOf(localSend), listOf("arm64-v8a", "armeabi-v7a"), "org.localsend.localsend_app",
    )
    eq("fixture.localsend.arm64", "LocalSend-1.19.1-android-arm64v8.apk", localSendArm64?.assetName)
    eq("fixture.localsend.arm64.channel", "default", localSendArm64?.channel)
    val localSendArmv7 = AppUpdatePolicy.pickCandidate(
        listOf(localSend), listOf("armeabi-v7a"), "org.localsend.localsend_app",
    )
    eq("fixture.localsend.armv7", "LocalSend-1.19.1-android-arm32v7.apk", localSendArmv7?.assetName)
    eq(
        "fixture.localsend.x64",
        "LocalSend-1.19.1-android-x64.apk",
        AppUpdatePolicy.pickCandidate(listOf(localSend), listOf("x86_64"), "org.localsend.localsend_app")?.assetName,
    )

    // Obtainium：已装包名区分 GitHub 渠道与 fdroid 渠道，候选里夹带 .sha256/.idsig 也不受影响
    val obtainium = fixtureRelease(
        "v1.7.6",
        "app-arm64-v8a-release.apk.sha256",
        "app-arm64-v8a-fdroid-release.apk.idsig",
        "app-arm64-v8a-fdroid-release.apk",
        "app-arm64-v8a-release.apk",
    )
    val obtainiumGithub = AppUpdatePolicy.pickCandidate(
        listOf(obtainium), listOf("arm64-v8a"), "dev.imranr.obtainium",
    )
    eq("fixture.obtainium.github", "app-arm64-v8a-release.apk", obtainiumGithub?.assetName)
    eq("fixture.obtainium.github.channel", "release", obtainiumGithub?.channel)
    val obtainiumFdroid = AppUpdatePolicy.pickCandidate(
        listOf(obtainium), listOf("arm64-v8a"), "dev.imranr.obtainium.fdroid",
    )
    eq("fixture.obtainium.fdroid", "app-arm64-v8a-fdroid-release.apk", obtainiumFdroid?.assetName)
    eq("fixture.obtainium.fdroid.channel", "fdroid", obtainiumFdroid?.channel)

    // Material Files：同包名两构建，默认选非 fdroid 的 universal，避免跨签名更新
    val materialFiles = fixtureRelease(
        "v1.7.5",
        "app-release-fdroid.apk",
        "app-release-universal.apk",
    )
    val materialPick = AppUpdatePolicy.pickCandidate(
        listOf(materialFiles), listOf("arm64-v8a"), "me.zhanghai.android.files",
    )
    eq("fixture.material.default", "app-release-universal.apk", materialPick?.assetName)
    eq("fixture.material.channel", "release", materialPick?.channel)

    // Magisk：debug 资产排在前面也必须跳过
    val magisk = fixtureRelease(
        "v31.1",
        "app-debug.apk",
        "Magisk-v31.1.apk",
    )
    val magiskPick = AppUpdatePolicy.pickCandidate(
        listOf(magisk), listOf("arm64-v8a"), "com.topjohnwu.magisk",
    )
    eq("fixture.magisk.release", "Magisk-v31.1.apk", magiskPick?.assetName)
    eq("fixture.magisk.channel", "default", magiskPick?.channel)

    // Nextcloud：generic 排在最后，也不能按顺序串到 gplay/huawei
    val nextcloud = fixtureRelease(
        "v35.1.1",
        "nextcloud-files-gplay-350010190.apk",
        "nextcloud-files-huawei-350010190.apk",
        "nextcloud-files-generic-350010190.apk",
    )
    val nextcloudPick = AppUpdatePolicy.pickCandidate(
        listOf(nextcloud), listOf("arm64-v8a"), "com.nextcloud.client",
    )
    eq("fixture.nextcloud.generic", "nextcloud-files-generic-350010190.apk", nextcloudPick?.assetName)

    // 存在非 debug 包时，即使没有 release 字样也排除 debug 包
    val mixedDebug = fixtureRelease("v2.0.0", "app-debug.apk", "app.apk")
    eq(
        "fixture.debug.excluded",
        "app.apk",
        AppUpdatePolicy.pickCandidate(listOf(mixedDebug), listOf("arm64-v8a"), "com.example.app")?.assetName,
    )

    // Termux：GitHub 只有 debug 构建，保留回退候选但显式标记 debug 渠道
    val termux = fixtureRelease("v0.118.3", "termux-app_v0.118.3+github-debug_arm64-v8a.apk")
    val termuxPick = AppUpdatePolicy.pickCandidate(
        listOf(termux), listOf("arm64-v8a"), "com.termux",
    )
    eq("fixture.termux.debug.asset", "termux-app_v0.118.3+github-debug_arm64-v8a.apk", termuxPick?.assetName)
    eq("fixture.termux.debug.channel", "debug", termuxPick?.channel)

    // Syncthing-Fork：真实 release 资产名含 _release_ 和 arm64-v8a，不被渠道词干扰
    val syncthing = fixtureRelease("v2.2.0.2", "com.github.catfriend1.syncthingfork_release_v2.2.0.2_arm64-v8a.apk")
    eq(
        "fixture.syncthing.arm64",
        "com.github.catfriend1.syncthingfork_release_v2.2.0.2_arm64-v8a.apk",
        AppUpdatePolicy.pickCandidate(listOf(syncthing), listOf("arm64-v8a"), "com.github.catfriend1.syncthingfork")?.assetName,
    )
}