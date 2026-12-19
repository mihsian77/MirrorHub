package io.github.mihsian77.mirrorhub

import kotlinx.serialization.json.Json
import java.io.File
import kotlin.system.exitProcess

private var passed = 0
private var failed = 0

private fun check(name: String, cond: Boolean, detail: String = "") {
    if (cond) {
        passed++
    } else {
        failed++
        println("FAIL  $name  $detail")
    }
}

private fun eq(name: String, expected: Any?, actual: Any?) = check(name, expected == actual, "expected=$expected actual=$actual")

fun main() {
    // GitHubUrl 解析
    val raw = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/README")
    eq("raw.kind", GitHubUrl.Kind.RAW, raw.kind)
    eq("raw.owner", "octocat", raw.owner)
    eq("raw.ref", "master", raw.ref)
    eq("raw.path", "README", raw.path)

    val release = GitHubUrl.parse("https://github.com/cli/cli/releases/download/v2.0.0/gh_2.0.0_checksums.txt")
    eq("release.kind", GitHubUrl.Kind.RELEASE, release.kind)
    eq("release.ref", "v2.0.0", release.ref)
    eq("release.path", "gh_2.0.0_checksums.txt", release.path)

    val blob = GitHubUrl.parse("https://github.com/torvalds/linux/blob/master/README?plain=1")
    eq("blob.kind", GitHubUrl.Kind.BLOB, blob.kind)
    eq("blob.path", "README", blob.path)

    val repo = GitHubUrl.parse("https://github.com/octocat/Hello-World.git")
    eq("repo.kind", GitHubUrl.Kind.REPO, repo.kind)
    eq("repo.name", "Hello-World", repo.repo)

    val author = GitHubUrl.parse("https://github.com/mihsian77?tab=repositories")
    eq("author.kind", GitHubUrl.Kind.AUTHOR, author.kind)
    eq("author.owner", "mihsian77", author.owner)
    eq("author.trailing", GitHubUrl.Kind.AUTHOR, GitHubUrl.parse("https://github.com/mihsian77/").kind)
    eq("raw.short", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("https://raw.githubusercontent.com/octocat").kind)

    eq("unknown", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("https://example.com/foo").kind)
    eq("empty", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("").kind)

    // 模板拼接
    val target = GitHubUrl.parse("https://github.com/cli/cli/releases/download/v2.0.0/gh_2.0.0_checksums.txt")
    eq(
        "tpl.github_url",
        "https://gh.example.com/https://github.com/cli/cli/releases/download/v2.0.0/gh_2.0.0_checksums.txt",
        LinkBuilder.build("https://gh.example.com/", "{node_url}/{github_url}", target),
    )

    val jsd = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/README")
    eq(
        "tpl.cdn_raw",
        "https://cdn.jsdelivr.net/gh/octocat/Hello-World@master/README",
        LinkBuilder.build("cdn.jsdelivr.net", "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}", jsd),
    )

    eq(
        "tpl.none",
        "https://gh.example.com/https://raw.githubusercontent.com/octocat/Hello-World/master/README",
        LinkBuilder.build("https://gh.example.com", null, jsd),
    )

    eq("normalize.domain", "https://cdn.jsdelivr.net", LinkBuilder.normalize("cdn.jsdelivr.net"))
    eq("normalize.slash", "https://gh.example.com", LinkBuilder.normalize("https://gh.example.com/"))
    eq("cap.release", "release", LinkBuilder.capabilityFor(target))
    eq("cap.repo", "clone", LinkBuilder.capabilityFor(repo))

    // bootstrap 解析与排序
    val boot = BootstrapLoader.parse(
        """
        {"schema_version":"1","source":"MirrorHub","count":2,"fetch_path":"https://x/mirrors.json",
         "updated_at":"2026-12-09T03:18:10Z","unknown_field":1,
         "nodes":[{"id":"b","url":"https://b.com","latency_ms":200},{"id":"a","url":"https://a.com","latency_ms":100}]}
        """.trimIndent()
    )
    eq("boot.count", 2, boot.count)
    eq("boot.fetch", "https://x/mirrors.json", boot.fetchPath)
    eq("boot.defaultFreshness", 14, boot.freshnessHours)
    eq("boot.order", listOf("a", "b"), BootstrapLoader.probeOrder(boot.nodes).map { it.id })
    eq(
        "boot.fetchUrls",
        listOf("https://x/mirrors.json", "https://fallback/mirrors.json"),
        BootstrapLoader.fetchUrls(boot, "https://fallback/mirrors.json"),
    )
    eq("boot.fetchUrls.dedup", 1, BootstrapLoader.fetchUrls(boot, "https://x/mirrors.json").size)
    eq("boot.fetchUrls.null", 1, BootstrapLoader.fetchUrls(null, "https://fallback/mirrors.json").size)

    // 缺字段时不能抛
    val empty = BootstrapLoader.parse("{}")
    eq("boot.empty", 0, empty.count)
    eq("boot.empty.nodes", 0, empty.nodes.size)

    // 收藏目标解析
    eq("fav.author", "author" to "mihsian77", FavoriteTarget.parse("mihsian77"))
    eq("fav.repo", "repo" to "mihsian77/MirrorHub", FavoriteTarget.parse("mihsian77/MirrorHub"))
    eq("fav.url.repo", "repo" to "mihsian77/MirrorHub", FavoriteTarget.parse("https://github.com/mihsian77/MirrorHub"))
    eq("fav.url.author", "author" to "mihsian77", FavoriteTarget.parse("https://github.com/mihsian77"))
    eq("fav.tag.url", "repo" to "mihsian77/MirrorHub", FavoriteTarget.parse("https://github.com/mihsian77/MirrorHub/releases/tag/data-v1"))
    eq("fav.api.repo", "repo" to "mihsian77/MirrorHub", FavoriteTarget.parse("https://api.github.com/repos/mihsian77/MirrorHub/releases"))
    eq("fav.api.user", "author" to "mihsian77", FavoriteTarget.parse("https://api.github.com/users/mihsian77"))
    eq("fav.dotgit", "repo" to "mihsian77/MirrorHub", FavoriteTarget.parse("github.com/mihsian77/MirrorHub.git"))
    eq("fav.empty", null, FavoriteTarget.parse("   "))
    eq("fav.foreign.host", null, FavoriteTarget.parse("https://example.com/foo"))
    eq("fav.bare.host", null, FavoriteTarget.parse("https://example.com"))

    // Release 与 tag 解析
    val relJson = json.parseToJsonElement(
        """
        [{"tag_name":"v1.2","published_at":"2026-12-01T00:00:00Z","prerelease":true,
          "assets":[{"name":"app.apk","size":1234,"browser_download_url":"https://github.com/a/b/releases/download/v1.2/app.apk"},
                    {"no_name":1}]},
         {"tag_name":"v1.1"},
         {"no_tag":true}]
        """.trimIndent()
    )
    val rels = GitHubApi.parseReleases(relJson)
    eq("rel.count", 2, rels.size)
    eq("rel.tag", "v1.2", rels[0].tagName)
    eq("rel.pre", true, rels[0].prerelease)
    eq("rel.assets", 1, rels[0].assets.size)
    eq("rel.asset.size", 1234L, rels[0].assets[0].size)
    eq("rel.asset.url", "https://github.com/a/b/releases/download/v1.2/app.apk", rels[0].assets[0].downloadUrl)
    eq("rel.empty.assets", 0, rels[1].assets.size)
    eq("rel.bad", 0, GitHubApi.parseReleases(json.parseToJsonElement("{}")).size)

    val tagJson = json.parseToJsonElement("""[{"name":"v2"},{"name":"v1"},{"x":1}]""")
    eq("tags", listOf("v2", "v1"), GitHubApi.parseTagNames(tagJson))
    eq("tags.bad", emptyList<String>(), GitHubApi.parseTagNames(json.parseToJsonElement("[]")))

    // 文件分类
    eq("cat.apk", FileCategory.APK, FileCategory.of("MirrorHub.apk"))
    eq("cat.zip", FileCategory.ARCHIVE, FileCategory.of("data-v1.zip"))
    eq("cat.png", FileCategory.IMAGE, FileCategory.of("screenshot.PNG"))
    eq("cat.md", FileCategory.DOC, FileCategory.of("README.md"))
    eq("cat.so", FileCategory.OTHER, FileCategory.of("libfoo.so"))
    eq("cat.noext", FileCategory.OTHER, FileCategory.of("LICENSE"))

    // 版本合并：Release 在前，只有 tag 的补源码包，重复 tag 不出两行
    val merged = GitHubApi.versionEntries(
        "a", "b",
        releases = rels,
        tags = listOf("v1.3-rc1", "v1.2", "v1.1", "v1.0"),
    )
    eq("ver.count", 4, merged.size)
    eq("ver.order", listOf("v1.2", "v1.1", "v1.3-rc1", "v1.0"), merged.map { it.tag })
    eq("ver.release.first", true, merged[0].fromRelease)
    eq("ver.tagonly", false, merged[2].fromRelease)
    eq("ver.tagonly.zip", "https://github.com/a/b/archive/refs/tags/v1.3-rc1.zip", merged[2].sourceZip)
    eq("ver.tagonly.tar", "https://github.com/a/b/archive/refs/tags/v1.0.tar.gz", merged[3].sourceTar)
    eq("ver.tagonly.assets", 0, merged[2].assets.size)

    // 版本表按时间倒序：有发布时间的在前、新的在上，没时间的排最后并保持原顺序
    val relTimed = listOf(
        GitHubApi.ReleaseItem("v2.0", "2026-12-01T00:00:00Z", false, null, emptyList()),
        GitHubApi.ReleaseItem("v1.0", "2026-10-01T00:00:00Z", false, null, emptyList()),
    )
    val mixed = GitHubApi.versionEntries("a", "b", relTimed, listOf("v1.5-rc1", "v1.1"))
    eq("ver.time.order", listOf("v2.0", "v1.0", "v1.5-rc1", "v1.1"), mixed.map { it.tag })
    val mixedDated = GitHubApi.withTagDates(
        mixed,
        mapOf("v1.5-rc1" to "2026-11-15T00:00:00Z", "v1.1" to "2026-09-01T00:00:00Z"),
    )
    eq("ver.time.merge", listOf("v2.0", "v1.5-rc1", "v1.0", "v1.1"), mixedDated.map { it.tag })

    // 仓库信息解析
    val info = GitHubApi.parseRepoInfo(
        json.parseToJsonElement("""{"full_name":"a/b","description":"d","stargazers_count":7,"pushed_at":"2026-12-01T00:00:00Z","language":"Kotlin","license":{"spdx_id":"MIT"},"forks_count":3,"fork":true,"default_branch":"main"}"""),
        "a/b",
    )
    eq("info.name", "a/b", info?.fullName)
    eq("info.stars", 7, info?.stars)
    eq("info.lang", "Kotlin", info?.language)
    eq("info.license", "MIT", info?.license)
    eq("info.forks", 3, info?.forks)
    eq("info.fork", true, info?.isFork)
    eq("info.branch", "main", info?.defaultBranch)
    eq("info.bad", null, GitHubApi.parseRepoInfo(json.parseToJsonElement("[]"), "a/b"))

    // 节点池快照：新鲜度、可用性、新旧取舍
    val snapNew = """{"updated_at":"2026-12-10T09:39:09Z","nodes":[{"id":"a","url":"https://a"}]}"""
    val snapOld = """{"updated_at":"2026-12-09T20:00:56Z","nodes":[{"id":"b","url":"https://b"}]}"""
    val now = java.time.Instant.parse("2026-12-10T12:00:00Z")
    eq("pool.at", java.time.Instant.parse("2026-12-10T09:39:09Z"), PoolRefresh.updatedAt(snapNew))
    eq("pool.at.bad", null, PoolRefresh.updatedAt("""{"nodes":[]}"""))
    eq("pool.fresh", false, PoolRefresh.isStale(PoolRefresh.updatedAt(snapNew), now, 24))
    eq("pool.stale", true, PoolRefresh.isStale(PoolRefresh.updatedAt(snapOld), now, 14))
    eq("pool.stale.null", true, PoolRefresh.isStale(null, now))
    eq("pool.usable", true, PoolRefresh.isUsable(snapNew))
    eq("pool.usable.empty", false, PoolRefresh.isUsable("""{"updated_at":"2026-12-10T09:39:09Z","nodes":[]}"""))
    eq("pool.usable.bad", false, PoolRefresh.isUsable("""{"nodes":"""))
    eq("pool.newer", true, PoolRefresh.isNewer(snapNew, snapOld))
    eq("pool.newer.same", false, PoolRefresh.isNewer(snapNew, snapNew))
    eq("pool.newer.than.empty", true, PoolRefresh.isNewer(snapNew, ""))
    eq("pool.pick.cache", snapNew, PoolRefresh.pickSnapshot(snapNew, snapOld))
    eq("pool.pick.asset", snapNew, PoolRefresh.pickSnapshot(snapOld, snapNew))
    eq("pool.pick.noCache", snapNew, PoolRefresh.pickSnapshot(null, snapNew))

    val bootForFetch = BootstrapLoader.parse(
        """{"fetch_path":"https://raw.example/mirrors.json","nodes":[
           {"id":"slow","url":"https://slow","latency_ms":300},
           {"id":"fast","url":"https://fast/","latency_ms":50}]}"""
    )
    val urls = PoolRefresh.fetchUrls(bootForFetch)
    eq("pool.fetch.order", "https://fast/https://raw.example/mirrors.json", urls[0])
    eq("pool.fetch.tail", "https://raw.example/mirrors.json", urls.last())
    eq("pool.fetch.count", 3, urls.size)

    // 接口节点：跳过连不上的，限制尝试数量
    val eps = (1..8).map { GitHubApi.ApiEndpoint("n$it", "https://n$it") }
    eq("api.live.limit", 6, GitHubApi.liveEndpoints(eps, emptySet()).size)
    eq("api.live.skip", listOf("https://n2", "https://n3"), GitHubApi.liveEndpoints(eps, setOf("https://n1")).take(2).map { it.base })


    // 分页：不满一页就停，到上限标 truncated，中间页失败保留已取到的
    var calls = 0
    val p214 = GitHubApi.collectPages(maxPages = 5, perPage = 100) { page ->
        calls++
        when (page) { 1 -> List(100) { "a$it" }; 2 -> List(100) { "b$it" }; 3 -> List(14) { "c$it" }; else -> null }
    }
    eq("page.count", 214, p214.items.size)
    eq("page.truncated.false", false, p214.truncated)
    eq("page.calls", 3, calls)
    val p500 = GitHubApi.collectPages(maxPages = 5, perPage = 100) { List(100) { "x" } }
    eq("page.truncated.true", true, p500.truncated)
    eq("page.capped", 500, p500.items.size)
    val pFail = GitHubApi.collectPages(maxPages = 5, perPage = 100) { page ->
        if (page == 1) List(100) { "y" } else null
    }
    eq("page.fail.keep", 100, pFail.items.size)
    eq("page.fail.mayHaveMore", true, pFail.truncated)
    eq("page.empty", 0, GitHubApi.collectPages(5, 100) { emptyList<String>() }.items.size)

    // Release 带页面地址，版本表从这里取浏览器入口
    val relWithUrl = GitHubApi.parseReleases(
        json.parseToJsonElement("""[{"tag_name":"v1","html_url":"https://github.com/a/b/releases/tag/v1","assets":[]}]""")
    )
    eq("rel.htmlUrl", "https://github.com/a/b/releases/tag/v1", relWithUrl[0].htmlUrl)
    eq(
        "ver.releaseUrl",
        "https://github.com/a/b/releases/tag/v1",
        GitHubApi.versionEntries("a", "b", relWithUrl, emptyList())[0].releaseUrl,
    )


    // Release 正文去 markdown 记号
    eq(
        "notes.plain",
        "标题\n\n资产\n\n· a.zip：包\n链接 https://x",
        Notes.plain("## 标题\n\n**资产**\n\n- `a.zip`：包\n[链接](https://x)"),
    )
    eq("notes.fence", "代码", Notes.plain("```\n代码\n```"))
    eq("notes.quote", "提示", Notes.plain("> 提示"))
    eq("notes.blank", "", Notes.plain("\n\n"))


    // 资产按平台分组，组内顺序照旧、条目不丢
    eq("asset.apk", "Android", AssetGroup.kindOf("app-debug.apk"))
    eq("asset.win", "Windows", AssetGroup.kindOf("gh_2.0_windows_amd64.zip"))
    eq("asset.mac", "macOS", AssetGroup.kindOf("gh_2.0_macOS_arm64.zip"))
    eq("asset.linux", "Linux", AssetGroup.kindOf("gh_2.0_linux_amd64.tar.gz"))
    eq("asset.source", "源码", AssetGroup.kindOf("neovim-src.tar.gz"))
    eq("asset.other", "其他", AssetGroup.kindOf("checksums.txt"))
    val grouped = AssetGroup.group(
        listOf(
            GitHubApi.ReleaseAsset("a.apk", 1, "u1"),
            GitHubApi.ReleaseAsset("b.zip", 2, "u2"),
            GitHubApi.ReleaseAsset("c.deb", 3, "u3"),
        )
    )
    eq("asset.sections", listOf("Android", "Linux", "其他"), grouped.map { it.label })
    eq("asset.keep", 3, grouped.sumOf { it.assets.size })

    // tag 日期：提交时间解析，只补 tag-only 且没日期的行
    val commitJson = json.parseToJsonElement("""{"commit":{"committer":{"date":"2026-11-20T09:00:00Z"}}}""")
    eq("tagDate.parse", "2026-11-20T09:00:00Z", GitHubApi.parseCommitDate(commitJson))
    eq("tagDate.empty", null, GitHubApi.parseCommitDate(json.parseToJsonElement("{}")))
    val tagOnly = GitHubApi.versionEntries("a", "b", emptyList(), listOf("v1", "v2"))
    val dated = GitHubApi.withTagDates(tagOnly, mapOf("v1" to "2026-11-20T09:00:00Z"))
    eq("tagDate.fill", "2026-11-20T09:00:00Z", dated[0].publishedAt)
    eq("tagDate.miss", null, dated[1].publishedAt)


    // 版本筛选：类型与搜索同时生效，忽略大小写
    val sample = listOf(
        GitHubApi.VersionEntry("v1.0", true, "2026-12-01T00:00:00Z", false, null, emptyList(), "z", "t"),
        GitHubApi.VersionEntry("v1.1-rc1", true, "2026-12-02T00:00:00Z", true, null, emptyList(), "z", "t"),
        GitHubApi.VersionEntry("data-v1", false, null, false, null, emptyList(), "z", "t"),
    )
    eq("filter.all", 3, VersionFilter.apply(sample, "", VersionFilter.ALL).size)
    eq("filter.release", 1, VersionFilter.apply(sample, "", VersionFilter.RELEASE).size)
    eq("filter.prerelease", 1, VersionFilter.apply(sample, "", VersionFilter.PRERELEASE).size)
    eq("filter.tag", 1, VersionFilter.apply(sample, "", VersionFilter.TAG).size)
    eq("filter.query", 1, VersionFilter.apply(sample, "rc", VersionFilter.ALL).size)
    eq("filter.query.ci", 1, VersionFilter.apply(sample, "DATA", VersionFilter.TAG).size)
    eq("filter.combo.empty", 0, VersionFilter.apply(sample, "v1.0", VersionFilter.TAG).size)

    // 草稿 Release 不进版本表
    val withDraft = GitHubApi.parseReleases(
        json.parseToJsonElement(
            """[{"tag_name":"v2","draft":true,"assets":[]},{"tag_name":"v1","draft":false,"assets":[]}]"""
        )
    )
    eq("draft.filtered", listOf("v1"), withDraft.map { it.tagName })

    // 下载落盘：清路径、同名不覆盖、半成品独立
    eq("name.slash", "x.zip", DownloadFiles.sanitize("../../x.zip"))
    eq("name.backslash", "a.zip", DownloadFiles.sanitize("dir\\a.zip"))
    eq("name.colon", "a_b.zip", DownloadFiles.sanitize("a:b.zip"))
    eq("name.blank", "download", DownloadFiles.sanitize("   "))
    run {
        val dir = java.nio.file.Files.createTempDirectory("mh-dl").toFile()
        try {
            val first = DownloadFiles.targetFile(dir, "app.apk")
            eq("name.first", "app.apk", first.name)
            first.writeText("old")
            val second = DownloadFiles.targetFile(dir, "app.apk")
            eq("name.unique", "app (1).apk", second.name)
            eq("part.name", "app (1).apk.part", DownloadFiles.partFile(second).name)
            val part = DownloadFiles.partFile(second)
            part.writeText("new")
            eq("part.finish", true, DownloadFiles.finish(part, second))
            eq("part.finished.content", "new", second.readText())
            eq("part.gone", false, part.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    // 测速失败原因的人话映射
    eq("probe.timeout", "连接超时", ProbeFailure.label("SocketTimeoutException"))
    eq("probe.403", "HTTP 403：节点拒绝访问，多半不代理这个地址", ProbeFailure.label("HTTP 403"))
    eq("probe.mismatch", "返回内容不对：节点改写或限流", ProbeFailure.label("content_mismatch"))
    eq("probe.other", "HTTP 404", ProbeFailure.label("HTTP 404"))
    eq("probe.null", "", ProbeFailure.label(null))

    // 下载失败的人话映射：剥掉节点前缀，带上试过几个节点
    eq(
        "dl.http404",
        "试了 3 个节点：镜像上没有这个文件（404）",
        DownloadFailure.label("node-a: IOException HTTP 404", 3),
    )
    eq("dl.timeout", "超时，节点没响应", DownloadFailure.label("node-b: SocketTimeoutException Read timed out"))
    eq("dl.range", "断点续传对不上，重下也没成", DownloadFailure.label("node-c: range_not_satisfiable", 1))
    eq("dl.none", "没有可用节点", DownloadFailure.label("没有可用节点"))
    eq("dl.blank", "未知原因", DownloadFailure.label(null))
    eq("dl.5xx", "试了 2 个节点：节点或上游出错（502）", DownloadFailure.label("node-d: IOException HTTP 502", 2))
    // 多节点失败：原因汇总，出现次数多的排前面，不能只留最后一个节点的错
    eq(
        "dl.sum.same",
        "试了 2 个节点：镜像上没有这个文件（404）",
        DownloadFailure.summary(listOf("a: IOException HTTP 404", "b: IOException HTTP 404"), 2),
    )
    eq(
        "dl.sum.mixed",
        "试了 3 个节点：2 个 镜像上没有这个文件（404）；1 个 超时，节点没响应",
        DownloadFailure.summary(
            listOf("a: IOException HTTP 404", "b: SocketTimeoutException Read timed out", "c: IOException HTTP 404"),
            3,
        ),
    )
    eq("dl.sum.empty", "没有可用节点", DownloadFailure.summary(emptyList(), 0, "没有可用节点"))

    // 仓库条目解析：公共字段、license 过滤 NOASSERTION、topics 缺失
    val repoJson = Json.parseToJsonElement(
        """
        {"full_name":"a/b","fork":true,"stargazers_count":12,"language":"C++",
         "topics":["wine","android"],"forks_count":3,"open_issues_count":1,
         "license":{"spdx_id":"GPL-3.0"},"archived":false,"private":false,
         "visibility":"public","homepage":"","default_branch":"main","size":2048,
         "updated_at":"2026-12-01T00:00:00Z","description":"x"}
        """.trimIndent()
    )
    val parsed = GitHubApi.parseRepoItem(repoJson)
    eq("repo.fullName", "a/b", parsed?.fullName ?: "")
    eq("repo.fork", true, parsed?.isFork ?: false)
    eq("repo.lang", "C++", parsed?.language ?: "")
    eq("repo.topics", listOf("wine", "android"), parsed?.topics ?: emptyList<String>())
    eq("repo.license", "GPL-3.0", parsed?.license ?: "")
    eq("repo.homepage", null, parsed?.homepage)
    eq("repo.size", 2048, parsed?.sizeKb ?: 0)
    eq("repo.branch", "main", parsed?.defaultBranch ?: "")
    val noLicense = GitHubApi.parseRepoItem(
        Json.parseToJsonElement("""{"full_name":"c/d","license":{"spdx_id":"NOASSERTION"}}""")
    )
    eq("repo.noassertion", null, noLicense?.license)
    eq("repo.baditem", null, GitHubApi.parseRepoItem(Json.parseToJsonElement("""{"x":1}""")))

    // 下载候选排序：本机测过且通的按实测延迟排前面，没测的保持原顺序，失败的沉底
    val cands = listOf(
        Candidate("a", "a.example", latencyMs = 50),
        Candidate("b", "b.example", latencyMs = 60),
        Candidate("c", "c.example", latencyMs = 70),
        Candidate("d", "d.example", latencyMs = 80),
        Candidate("e", "e.example", latencyMs = 90),
    )
    val ranked = rankCandidatesForDownload(
        cands,
        mapOf(
            "a" to ProbeRank(false, null),
            "b" to ProbeRank(true, 240),
            "c" to ProbeRank(null, null),
            "d" to ProbeRank(true, 90),
            "e" to ProbeRank(null, 70),
        ),
    )
    eq("rank.ids", listOf("d", "b", "c", "e", "a"), ranked.map { it.id })
    eq("rank.latency", listOf(90, 240, null, null, null), ranked.map { it.latencyMs })
    // 还没测过：保持快照顺序，不用服务端延迟重排
    eq(
        "rank.noprobe",
        listOf("a", "b", "c"),
        rankCandidatesForDownload(cands.take(3), cands.take(3).associate { it.id to ProbeRank(null, it.latencyMs) }).map { it.id },
    )
    // 测速失败但有旧延迟：排最后且延迟清空

    // 下载器：本地 HTTP 服务模拟 404、超时、慢响应，验证不重试、连续 4xx 早停和取消能断开阻塞中的连接
    run {
        val dir = java.nio.file.Files.createTempDirectory("mirrorhub-dl-test").toFile()
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val hits = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
        val pool = java.util.concurrent.Executors.newCachedThreadPool()
        server.executor = pool
        server.createContext("/") { ex ->
            val path = ex.requestURI.path
            hits.computeIfAbsent(path) { java.util.concurrent.atomic.AtomicInteger() }.incrementAndGet()
            try {
                when {
                    path.endsWith("/slow.txt") -> {
                        Thread.sleep(4000)
                        val b = "late".toByteArray()
                        ex.sendResponseHeaders(200, b.size.toLong())
                        ex.responseBody.use { it.write(b) }
                    }
                    path.endsWith("/missing.txt") -> {
                        val b = "missing".toByteArray()
                        ex.sendResponseHeaders(404, b.size.toLong())
                        ex.responseBody.use { it.write(b) }
                    }
                    else -> {
                        val b = "ok".toByteArray()
                        ex.sendResponseHeaders(200, b.size.toLong())
                        ex.responseBody.use { it.write(b) }
                    }
                }
            } catch (_: Exception) {
                // 客户端取消/超时断开后写回响应会失败，测试里忽略
            }
        }
        server.start()
        val port = server.address.port
        val rawMissing = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/missing.txt")
        val rawSlow = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/slow.txt")
        fun cand(id: String) = Candidate(id, "http://127.0.0.1:$port/$id", "http://127.0.0.1:$port/$id/{path}")
        try {
            // 单节点 404：同一个节点不重试第二次
            val one = Downloader.download(rawMissing, listOf(cand("one")), File(dir, "one.part"), timeoutMs = 2000)
            eq("dl.404.ok", false, one.ok)
            eq("dl.404.attempts", 1, hits["/one/missing.txt"]?.get())
            eq(
                "dl.404.sum",
                "镜像上没有这个文件（404）",
                DownloadFailure.summary(one.errors, one.nodesTried, one.error),
            )
            // 连续 5 个节点 404 就收手，剩下 3 个不再请求
            val stop = Downloader.download(rawMissing, (1..8).map { cand("m$it") }, File(dir, "many.part"), timeoutMs = 2000)
            eq("dl.404stop.ok", false, stop.ok)
            eq("dl.404stop.tried", 5, stop.nodesTried)
            eq("dl.404stop.hits", 5, (1..8).sumOf { hits["/m$it/missing.txt"]?.get() ?: 0 })
            // 超时：同一节点不试第二次，错误串还是原来的格式
            val to = Downloader.download(rawSlow, listOf(cand("to")), File(dir, "to.part"), timeoutMs = 400)
            eq("dl.timeout.ok", false, to.ok)
            eq("dl.timeout.attempts", 1, hits["/to/slow.txt"]?.get())
            check("dl.timeout.reason", to.errors.singleOrNull()?.contains("SocketTimeoutException") == true, to.errors.toString())
            // 取消：服务端 4 秒后才回响应头，取消后应该立刻断开阻塞中的连接
            val flag = java.util.concurrent.atomic.AtomicBoolean(false)
            Thread {
                Thread.sleep(400)
                flag.set(true)
            }.apply { isDaemon = true; start() }
            val started = System.currentTimeMillis()
            val cancelled = Downloader.download(
                rawSlow, listOf(cand("cx")), File(dir, "cx.part"), timeoutMs = 30_000, shouldCancel = { flag.get() },
            )
            val elapsed = System.currentTimeMillis() - started
            eq("dl.cancel.flag", true, cancelled.cancelled)
            check("dl.cancel.fast", elapsed < 2500, "elapsed=$elapsed")
        } finally {
            server.stop(0)
            pool.shutdownNow()
            dir.deleteRecursively()
        }
    }

    println("$passed passed, $failed failed")
    if (failed > 0) exitProcess(1)
}
