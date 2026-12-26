package com.mirrorhub.android

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

/** 从系统 PackageManager 读到的已安装应用身份；只读名称、版本、签名与原生标识，不联网。 */
data class DeviceAppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val signerSha256: String?,
    val signerCount: Int,
)

/**
 * 已安装应用读取。
 * 注册应用只按包名核对；扫描只在用户明确点击时查询桌面可见应用（launcher queries），
 * 不申请 QUERY_ALL_PACKAGES，也不读取无关应用数据。
 */
object InstalledApps {

    fun lookup(context: Context, packageName: String): DeviceAppInfo? = runCatching {
        lookup(context.packageManager, packageName)
    }.getOrNull()

    /** 扫描桌面可见的非系统应用；是否登记由调用方决定。 */
    fun scanLauncher(context: Context): List<DeviceAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolves = runCatching {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())
        return resolves.asSequence()
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                runCatching {
                    val info = packageInfo(pm, pkg) ?: return@runCatching null
                    val app = info.applicationInfo ?: return@runCatching null
                    val system = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    if (system) return@runCatching null
                    toDeviceApp(pm, info, pm.getApplicationLabel(app).toString().ifBlank { pkg })
                }.getOrNull()
            }
            .sortedWith(compareBy<DeviceAppInfo> { it.label.lowercase() }.thenBy { it.packageName })
            .toList()
    }

    private fun lookup(pm: PackageManager, packageName: String): DeviceAppInfo? {
        val info = packageInfo(pm, packageName) ?: return null
        val app = info.applicationInfo
        val label = app?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
            ?: packageName
        return toDeviceApp(pm, info, label)
    }

    private fun packageInfo(pm: PackageManager, packageName: String): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        return runCatching { pm.getPackageInfo(packageName, flags) }.getOrNull()
    }

    private fun toDeviceApp(pm: PackageManager, info: PackageInfo, label: String): DeviceAppInfo {
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        val signers = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            }
        }.getOrNull()
        val first = signers?.firstOrNull()
        return DeviceAppInfo(
            packageName = info.packageName,
            label = label,
            versionName = info.versionName.orEmpty(),
            versionCode = versionCode,
            signerSha256 = first?.let { runCatching { FileHash.sha256(it.toByteArray()) }.getOrNull() },
            signerCount = signers?.size ?: 0,
        )
    }
}
