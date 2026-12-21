package io.github.mihsian77.mirrorhub

import android.content.Context
import java.io.File

/**
 * 节点池快照的本地缓存。装包自带的 assets 只在缓存没有、验签失败或比它旧时用，
 * 拉回来的数据与签名一起写到 filesDir，下次启动先验签再读，不必每次开局都打节点。
 */
class MirrorStore(context: Context) {

    private val dir = context.applicationContext.filesDir
    private val file = File(dir, "mirrors-cache.json")
    private val sigFile = File(dir, "mirrors-cache.sig")

    fun read(): String? = runCatching {
        if (file.isFile) file.readText() else null
    }.getOrNull()

    fun readSignature(): String? = runCatching {
        if (sigFile.isFile) sigFile.readText() else null
    }.getOrNull()

    /** 先写临时文件再改名，进程被杀时不会留下半截 JSON；签名与数据分开保存，任一缺失都按验签失败回退 */
    fun write(text: String, signature: String) {
        runCatching {
            val tmp = File(dir, "mirrors-cache.json.tmp")
            val tmpSig = File(dir, "mirrors-cache.sig.tmp")
            tmp.writeText(text)
            tmpSig.writeText(signature.trim() + "\n")
            replace(tmp, file)
            replace(tmpSig, sigFile)
        }
    }

    private fun replace(tmp: File, target: File) {
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }
}
