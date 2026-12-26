package com.mirrorhub.android

private fun asset(name: String, size: Long = 1000, digest: String? = null) =
    GitHubApi.ReleaseAsset(name, size, "https://example.com/$name", digest)

private fun release(tag: String, assets: List<GitHubApi.ReleaseAsset>, prerelease: Boolean = false, at: String = "2026-12-01T00:00:00Z") =
    GitHubApi.VersionEntry(
        tag = tag,
        fromRelease = true,
        publishedAt = at,
        prerelease = prerelease,
        notes = null,
        assets = assets,
        sourceZip = "",
        sourceTar = "",
        releaseUrl = "https://github.com/o/r/releases/tag/$tag",
    )

private fun apkInfo(
    pkg: String = "com.example.app",
    code: Long? = 20,
    signer: String? = "aa".repeat(32),
    signerCount: Int = 1,
    minSdk: Int? = 26,
    abis: List<String> = emptyList(),
) = ApkInfo(
    packageName = pkg,
    versionCode = code,
    versionName = "2.0.0",
    minSdk = minSdk,
    signerSha256 = signer,
    signerCount = signerCount,
    nativeAbis = abis,
)

internal fun runAppUpdatePolicyTests() {
    val arm64 = "arm64"
    val newer = release("v2.1.0", listOf(asset("app-arm64-v8a.apk"), asset("app-armeabi-v7a.apk")), at = "2026-12-20T00:00:00Z")
    val older = release("v2.0.0", listOf(asset("app-universal.apk")), at = "2026-12-01T00:00:00Z")
    val pre = release("v2.2.0-beta", listOf(asset("app-arm64-v8a.apk")), prerelease = true, at = "2026-12-25T00:00:00Z")
    val picked = AppUpdatePolicy.pickCandidate(listOf(newer, older, pre), listOf(arm64, "armv7"))
    check("appupd.pick.tag", picked?.tag == "v2.1.0", picked.toString())
    eq("appupd.pick.asset", "app-arm64-v8a.apk", picked?.assetName)
    eq("appupd.pick.size", 1000L, picked?.assetSize)
    eq("appupd.pick.url", "https://example.com/app-arm64-v8a.apk", picked?.downloadUrl)

    val universalOnly = release("v3.0.0", listOf(asset("app-universal.apk")))
    eq("appupd.pick.universal", "app-universal.apk", AppUpdatePolicy.pickCandidate(listOf(universalOnly), listOf("arm64"))?.assetName)
    val untagged = release("v3.0.0", listOf(asset("app.apk")))
    eq("appupd.pick.untagged", "app.apk", AppUpdatePolicy.pickCandidate(listOf(untagged), emptyList())?.assetName)
    val wrongAbi = release("v3.0.0", listOf(asset("app-x86_64.apk")))
    eq("appupd.pick.wrongabi", null, AppUpdatePolicy.pickCandidate(listOf(wrongAbi), listOf("arm64")))
    val tagOnly = GitHubApi.VersionEntry("v9.0.0", fromRelease = false, publishedAt = null, prerelease = false, notes = null, assets = emptyList(), sourceZip = "", sourceTar = "")
    eq("appupd.pick.tagonly", null, AppUpdatePolicy.pickCandidate(listOf(tagOnly), listOf("arm64")))

    check("appupd.avail.newer", AppUpdatePolicy.isUpdateAvailable("v2.1.0", "2.0.0", null))
    check("appupd.avail.same", !AppUpdatePolicy.isUpdateAvailable("v2.0.0", "2.0.0", null))
    check("appupd.avail.skipped", !AppUpdatePolicy.isUpdateAvailable("v2.1.0", "2.0.0", "v2.1.0"))
    check("appupd.avail.newerthanskip", AppUpdatePolicy.isUpdateAvailable("v2.2.0", "2.0.0", "v2.1.0"))
    check("appupd.avail.unknownver", AppUpdatePolicy.isUpdateAvailable("v2.1.0", "", null))
    check("appupd.skipped", AppUpdatePolicy.isSkipped("v2.1.0", "2.1.0") && !AppUpdatePolicy.isSkipped("v2.2.0", "v2.1.0"))

    val installed = InstalledAppIdentity("com.example.app", 10, "1.0.0", "AA:".repeat(32), 1)
    // 上面构造的签名带冒号和大写，校验器应归一化后比较。
    val normalizedInstalled = installed.copy(signerSha256 = "AA".repeat(32))
    check("appupd.verify.ok", AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(), 34, listOf("arm64")).ok)
    eq("appupd.verify.pkg", "包名不一致（com.other ≠ com.example.app）",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(pkg = "com.other")).message)
    eq("appupd.verify.code.same", "候选版本未高于已安装版本（code 10 ≤ 10）",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(code = 10)).message)
    eq("appupd.verify.code.older", "候选版本未高于已安装版本（code 9 ≤ 10）",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(code = 9)).message)
    eq("appupd.verify.code.none", "候选 APK 缺少 versionCode",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(code = null)).message)
    eq("appupd.verify.signer.mismatch", "签名证书不一致，已拦截安装",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(signer = "bb".repeat(32))).message)
    eq("appupd.verify.signer.missing", "候选 APK 未读取到签名证书，已拦截更新",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(signer = null)).message)
    eq("appupd.verify.installed.missing", "无法读取已安装应用的签名证书，已拦截更新",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled.copy(signerSha256 = ""), apkInfo()).message)
    eq("appupd.verify.multi", "暂不支持多位签名者的更新校验",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(signerCount = 2)).message)
    eq("appupd.verify.minsdk", "候选 APK 要求 Android API 35，本机为 API 34",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(minSdk = 35), 34).message)
    eq("appupd.verify.abi", "候选 APK 原生架构（x86）与本机不兼容",
        AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(abis = listOf("x86")), 34, listOf("arm64", "armv7")).message)
    check("appupd.verify.abi.ok", AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(abis = listOf("arm64-v8a")), 34, listOf("arm64")).ok)
    check("appupd.verify.abi.noapkabis", AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(abis = emptyList()), 34, listOf("arm64")).ok)
    check("appupd.verify.abi.nodevice", AppUpdatePolicy.verifyCandidate(normalizedInstalled, apkInfo(abis = listOf("x86")), 34, emptyList()).ok)
    eq("appupd.norm.signer", "aabb", AppUpdatePolicy.normalizeSigner("AA:BB"))
    eq("appupd.norm.abi", "arm64", AppUpdatePolicy.normalizeAbi("arm64-v8a"))
}
