package io.github.mihsian77.mirrorhub

import android.content.Context
import java.io.File

/**
 * 节点池快照的本地缓存。装包自带的 assets 只在缓存没有或比它旧时用，
 * 拉回来的数据写到 filesDir，下次启动直接读，不必每次开局都打节点。
 */
class MirrorStore(context: Context) {

    private val dir = context.applicationContext.filesDir
    private val file = File(dir, "mirrors-cache.json")

    fun read(): String? = runCatching {
        if (file.isFile) file.readText() else null
    }.getOrNull()

    /** 先写临时文件再改名，进程被杀时不会留下半截 JSON */
    fun write(text: String) {
        runCatching {
            val tmp = File(dir, "mirrors-cache.json.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }
}
