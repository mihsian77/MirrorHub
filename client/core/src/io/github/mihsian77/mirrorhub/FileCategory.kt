package io.github.mihsian77.mirrorhub

/** 下载文件的分类，文件管理页按这个分组。 */
object FileCategory {
    const val APK = "安装包"
    const val ARCHIVE = "压缩包"
    const val IMAGE = "图片"
    const val DOC = "文档"
    const val OTHER = "其他"

    /** 分组顺序，从常用到不常用 */
    val ORDER = listOf(APK, ARCHIVE, IMAGE, DOC, OTHER)

    fun of(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "apk", "aab", "apks" -> APK
            "zip", "7z", "rar", "tar", "gz", "tgz", "xz", "zst", "bz2", "iso" -> ARCHIVE
            "png", "jpg", "jpeg", "gif", "webp", "svg", "bmp" -> IMAGE
            "txt", "md", "pdf", "json", "xml", "csv", "log", "html", "htm", "yml", "yaml" -> DOC
            else -> OTHER
        }
    }
}
