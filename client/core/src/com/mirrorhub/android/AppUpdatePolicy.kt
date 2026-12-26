package com.mirrorhub.android

/**
 * 已安装应用更新检查与候选 APK 校验的纯 Kotlin 规则。
 * 只处理 GitHub Release 资产选择、包名/版本/签名连续性/ABI 与最低 API 判断，不碰 Android API。
 */
data class InstalledAppIdentity(
    val packageName: String,
    val versionCode: Long,
    val versionName: String? = null,
    val signerSha256: String? = null,
    val signerCount: Int = 1,
)

data class AppUpdateCheck(
    val ok: Boolean,
    val message: String,
)

object AppUpdatePolicy {

    data class UpdateCandidate(
        val tag: String,
        val assetName: String,
        val assetSize: Long,
        val downloadUrl: String,
        val digest: String? = null,
        val publishedAt: String? = null,
        val notes: String? = null,
        val releaseUrl: String? = null,
    )

    /**
     * 从版本表里挑最新的正式 Release 中匹配本机 ABI 的 APK。
     * 只有 tag 的版本与预发布版本跳过；没有匹配 APK 的 Release 继续往前找。
     */
    fun pickCandidate(versions: List<GitHubApi.VersionEntry>, deviceAbis: List<String>): UpdateCandidate? {
        val devices = deviceAbis.map { normalizeAbi(it) }.filter { it.isNotBlank() }.distinct()
        val ordered = GitHubApi.sortVersions(versions)
        for (version in ordered) {
            if (!version.fromRelease || version.prerelease) continue
            val assets = version.assets.filter { it.name.lowercase().endsWith(".apk") }
            if (assets.isEmpty()) continue
            val picked = assets.mapIndexedNotNull { index, asset ->
                val abi = normalizeAbi(AssetGroup.abiOf(asset.name).orEmpty())
                val compatible = when {
                    abi.isBlank() || abi == "universal" -> true
                    devices.isEmpty() -> true
                    else -> abi in devices
                }
                if (!compatible) return@mapIndexedNotNull null
                val score = when {
                    abi.isBlank() -> 100
                    abi == "universal" -> 200
                    else -> devices.indexOf(abi).let { if (it >= 0) it else 300 }
                }
                Triple(score, index, asset)
            }.minWithOrNull(compareBy<Triple<Int, Int, GitHubApi.ReleaseAsset>> { it.first }.thenBy { it.second })
                ?: continue
            val asset = picked.third
            return UpdateCandidate(
                tag = version.tag,
                assetName = asset.name,
                assetSize = asset.size,
                downloadUrl = asset.downloadUrl,
                digest = asset.digest,
                publishedAt = version.publishedAt,
                notes = version.notes,
                releaseUrl = version.releaseUrl,
            )
        }
        return null
    }

    /** 最新 Release tag 是否高于当前版本且没有被用户跳过。 */
    fun isUpdateAvailable(latestTag: String?, installedVersionName: String?, skippedTag: String?): Boolean {
        val latest = latestTag?.trim().orEmpty()
        if (latest.isBlank()) return false
        if (!skippedTag.isNullOrBlank() && normalizeTag(latest) == normalizeTag(skippedTag)) return false
        if (installedVersionName.isNullOrBlank()) return true
        return GitHubApi.isNewerVersion(latest, installedVersionName)
    }

    fun isSkipped(latestTag: String?, skippedTag: String?): Boolean {
        if (latestTag.isNullOrBlank() || skippedTag.isNullOrBlank()) return false
        return normalizeTag(latestTag) == normalizeTag(skippedTag)
    }

    /**
     * 安装前校验候选 APK：包名一致、versionCode 严格递增、单个签名者的证书 SHA-256 连续、
     * 最低 API 不高于本机、原生 ABI 至少有一个与本机一致。
     */
    fun verifyCandidate(
        installed: InstalledAppIdentity,
        candidate: ApkInfo,
        deviceApi: Int? = null,
        deviceAbis: List<String> = emptyList(),
    ): AppUpdateCheck {
        if (candidate.packageName != installed.packageName) {
            return AppUpdateCheck(false, "包名不一致（${candidate.packageName} ≠ ${installed.packageName}）")
        }
        val candidateCode = candidate.versionCode
            ?: return AppUpdateCheck(false, "候选 APK 缺少 versionCode")
        if (candidateCode <= installed.versionCode) {
            return AppUpdateCheck(false, "候选版本未高于已安装版本（code $candidateCode ≤ ${installed.versionCode}）")
        }
        if (installed.signerCount > 1 || candidate.signerCount > 1) {
            return AppUpdateCheck(false, "暂不支持多位签名者的更新校验")
        }
        val oldSigner = normalizeSigner(installed.signerSha256)
        val newSigner = normalizeSigner(candidate.signerSha256)
        if (oldSigner.isBlank()) return AppUpdateCheck(false, "无法读取已安装应用的签名证书，已拦截更新")
        if (newSigner.isBlank()) return AppUpdateCheck(false, "候选 APK 未读取到签名证书，已拦截更新")
        if (oldSigner != newSigner) {
            return AppUpdateCheck(false, "签名证书不一致，已拦截安装")
        }
        val minSdk = candidate.minSdk
        if (minSdk != null && deviceApi != null && deviceApi > 0 && minSdk > deviceApi) {
            return AppUpdateCheck(false, "候选 APK 要求 Android API $minSdk，本机为 API $deviceApi")
        }
        val apkAbis = candidate.nativeAbis.map { normalizeAbi(it) }.filter { it.isNotBlank() }.distinct()
        if (apkAbis.isNotEmpty() && deviceAbis.isNotEmpty()) {
            val devices = deviceAbis.map { normalizeAbi(it) }.toSet()
            if (apkAbis.none { it in devices }) {
                return AppUpdateCheck(false, "候选 APK 原生架构（${apkAbis.joinToString("/")}）与本机不兼容")
            }
        }
        return AppUpdateCheck(true, "包名、版本与签名连续性校验通过")
    }

    fun normalizeSigner(raw: String?): String =
        raw.orEmpty().trim().lowercase().replace(":", "")

    fun normalizeAbi(raw: String): String {
        val value = raw.trim().lowercase()
        return when {
            value.contains("arm64") || value.contains("aarch64") -> "arm64"
            value == "x86_64" || value.contains("x64") || value.contains("amd64") -> "x64"
            value.contains("armv7") || value.contains("armeabi") -> "armv7"
            value == "x86" || value.contains("i386") || value.contains("i686") -> "x86"
            value == "universal" || value == "通用" -> "universal"
            else -> value
        }
    }

    private fun normalizeTag(tag: String): String =
        tag.trim().removePrefix("v").removePrefix("V")
}
