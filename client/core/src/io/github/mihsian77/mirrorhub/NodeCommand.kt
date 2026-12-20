package io.github.mihsian77.mirrorhub

/**
 * 给节点生成可直接复制的 curl / git clone 示例命令。
 * 占位符留给用户替换；能识别节点自己的 url_template（例如 jsDelivr）。
 */
object NodeCommand {

    data class Command(val label: String, val text: String)

    private const val RAW_SAMPLE = "https://raw.githubusercontent.com/OWNER/REPO/REF/FILE"
    private const val RELEASE_SAMPLE = "https://github.com/OWNER/REPO/releases/download/TAG/FILE"
    private const val CLONE_SAMPLE = "https://github.com/OWNER/REPO.git"

    fun build(nodeUrl: String, urlTemplate: String?, capabilities: List<String>): List<Command> {
        val caps = capabilities.ifEmpty { listOf("raw", "clone") }
        val out = mutableListOf<Command>()
        if ("raw" in caps) {
            val url = LinkBuilder.build(nodeUrl, urlTemplate, GitHubUrl.parse(RAW_SAMPLE))
            out += Command("curl · raw", "curl -L \"$url\" -o FILE")
        }
        if ("release" in caps) {
            val url = LinkBuilder.build(nodeUrl, urlTemplate, GitHubUrl.parse(RELEASE_SAMPLE))
            out += Command("curl · Release", "curl -L \"$url\" -o FILE")
        }
        if ("clone" in caps) {
            val url = LinkBuilder.build(nodeUrl, urlTemplate, GitHubUrl.parse(CLONE_SAMPLE))
            out += Command("git clone", "git clone \"$url\"")
        }
        return out
    }
}
