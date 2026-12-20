package io.github.mihsian77.mirrorhub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/**
 * 自定义保存目录：用系统文件选择器挑一个目录（SAF 授权），
 * 下载完成后把文件复制过去，或者单个文件手动导出。
 *
 * 下载本身仍写在应用私有目录——那边能随机写、能断点续传；
 * SAF 目录只作为导出目标，不参与下载过程。
 */
object ExportDir {

    private const val PREFS = "mirrorhub"
    private const val KEY_TREE = "export_tree"
    private const val KEY_AUTO = "export_auto"

    fun tree(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TREE, null)
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }

    fun auto(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO, true)

    fun save(context: Context, uri: Uri?, autoExport: Boolean = auto(context)) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (uri == null) {
            prefs.edit().remove(KEY_TREE).putBoolean(KEY_AUTO, autoExport).apply()
        } else {
            prefs.edit().putString(KEY_TREE, uri.toString()).putBoolean(KEY_AUTO, autoExport).apply()
        }
    }

    /** 目录名给人看：只留最后一段，别把整条 content:// 甩到界面上 */
    fun displayName(context: Context, uri: Uri): String = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(uri)
        docId.substringAfterLast(':').ifBlank { docId.substringAfterLast('/') }
    }.getOrDefault("已选目录")

    /** 单个文档在文件管理器里实际显示的文件名；SAF 重名会自动加 (1)，不能拿原名硬报 */
    fun displayNameOf(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    /** 把文件复制进授权的目录，返回落点（用目标文档实际名称）；失败返回 null */
    fun copyTo(context: Context, file: File, tree: Uri, mime: String): String? = runCatching {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree),
        )
        val target = DocumentsContract.createDocument(resolver, parent, mime, file.name)
            ?: return@runCatching null
        val copied = runCatching {
            resolver.openOutputStream(target)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } != null
        }.getOrDefault(false)
        if (!copied) {
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
            return@runCatching null
        }
        val actualName = displayNameOf(context, target) ?: file.name
        displayName(context, tree) + "/" + actualName
    }.getOrNull()

    fun intentForTree(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
        addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
    }

    /** 单个文件的「另存为」，标题预填文件名 */
    fun intentForSave(mime: String, name: String): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            putExtra(Intent.EXTRA_TITLE, name)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    /** 拿到授权后要报给系统长期保留，否则重启就失效 */
    fun persist(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }
}
