package io.github.mihsian77.mirrorhub

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

/** 打开和分享已下载的文件，走 FileProvider，不用申请存储权限。 */
object FileOpener {

    fun mimeOf(file: File): String {
        val ext = file.name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    /** 弹「打开方式」，装了多个能处理该类型的应用时自己挑 */
    fun open(context: Context, file: File): Boolean {
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeOf(file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "打开方式").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            // 个别系统对选择器也挑剔，退一步直接发隐式 Intent 让系统兜
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    fun share(context: Context, file: File): Boolean {
        if (!file.exists()) return false
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeOf(file)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            // 这里传进来的是 Application context，选择器的 Intent 也得带 NEW_TASK 才能拉起
            context.startActivity(Intent.createChooser(intent, "分享文件").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        } catch (e: Exception) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    // ---------- 外部工具衔接：只负责把链接/文件交给已安装的应用，不做静默安装 ----------

    private const val OBTAINIUM_PACKAGE = "dev.imranr.obtainium"
    private const val APPMANAGER_PACKAGE = "io.github.muntashirakon.AppManager"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private fun canHandle(context: Context, intent: Intent): Boolean =
        runCatching { intent.resolveActivity(context.packageManager) != null }.getOrDefault(false)

    /** Obtainium 的添加链接入口；没装或版本不认这个入口时返回 null，界面就不显示这一项 */
    fun obtainiumIntent(context: Context, url: String): Intent? {
        if (!url.contains("github.com")) return null
        val deep = Intent(Intent.ACTION_VIEW, Uri.parse("obtainium://add/$url")).apply {
            setPackage(OBTAINIUM_PACKAGE)
        }
        if (canHandle(context, deep)) return deep
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { setPackage(OBTAINIUM_PACKAGE) }
        return if (canHandle(context, web)) web else null
    }

    fun openObtainium(context: Context, url: String): Boolean {
        val intent = obtainiumIntent(context, url) ?: return false
        return runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** AppManager 的 APK 检查入口，只有装了 AppManager 且它能接住文件 URI 时才显示 */
    fun appManagerIntent(context: Context, file: File): Intent? {
        if (!file.name.lowercase().endsWith(".apk") || !file.exists()) return null
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return null
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            setPackage(APPMANAGER_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return if (canHandle(context, intent)) intent else null
    }

    fun openAppManager(context: Context, file: File): Boolean {
        val intent = appManagerIntent(context, file) ?: return false
        return runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** 用系统安装器打开 APK；安装确认仍由系统弹，不在应用里静默做 */
    fun installApk(context: Context, file: File): Boolean {
        if (!file.name.lowercase().endsWith(".apk") || !file.exists()) return false
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
