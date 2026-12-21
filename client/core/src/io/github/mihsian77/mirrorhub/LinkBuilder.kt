package io.github.mihsian77.mirrorhub

/**
 * 按节点的 url_template 拼加速地址。
 *
 * 模板里只认 node_url / github_url / owner / repo / ref / path 六个占位符，
 * 和 MirrorHub 的巡检脚本同一套约定；写错了在那边会被 validate 拦住。
 * 没模板的节点按 `{节点}/{原始地址}` 兜底，这也是 MirrorHub 契约里唯一保证的形态。
 */
object LinkBuilder {

    /** mirrors.json 里有节点只写域名不带协议（jsDelivr），拼之前补上 */
    fun normalize(url: String): String {
        val u = url.trim().trimEnd('/')
        return if (u.startsWith("http://") || u.startsWith("https://")) u else "https://$u"
    }

    private fun stripScheme(url: String): String =
        url.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')

    fun build(nodeUrl: String, template: String?, target: GitHubUrl): String {
        if (template.isNullOrBlank()) return "${normalize(nodeUrl)}/${target.original}"
        // 模板自己带 https:// 前缀的（jsDelivr 那种），节点地址要去掉协议，否则拼出 https://https://
        val templateHasScheme = template.contains("https://{node_url}") || template.contains("http://{node_url}")
        val base = if (templateHasScheme) stripScheme(nodeUrl) else normalize(nodeUrl)
        return template
            .replace("{node_url}", base)
            .replace("{github_url}", target.original)
            .replace("{owner}", target.owner)
            .replace("{repo}", target.repo)
            .replace("{ref}", target.ref.orEmpty())
            .replace("{path}", target.path.orEmpty())
    }

    /** 这个地址该用哪类能力：Release 产物和源码包走 release，仓库地址走 clone，其余按 raw */
    fun capabilityFor(target: GitHubUrl): String = when (target.kind) {
        GitHubUrl.Kind.RELEASE, GitHubUrl.Kind.ARCHIVE -> "release"
        GitHubUrl.Kind.REPO -> "clone"
        else -> "raw"
    }
}
