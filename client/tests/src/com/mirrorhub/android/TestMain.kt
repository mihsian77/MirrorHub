package com.mirrorhub.android

import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile
import kotlin.system.exitProcess

internal var passed = 0
internal var failed = 0

internal fun check(name: String, cond: Boolean, detail: String = "") {
    if (cond) {
        passed++
    } else {
        failed++
        println("FAIL  $name  $detail")
    }
}

internal fun eq(name: String, expected: Any?, actual: Any?) = check(name, expected == actual, "expected=$expected actual=$actual")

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
    eq("blob.kind", GitHubUrl.Kind.RAW, blob.kind)
    eq("blob.path", "README", blob.path)
    eq("blob.original.raw", "https://raw.githubusercontent.com/torvalds/linux/master/README", blob.original)

    val releasePage = GitHubUrl.parse("https://github.com/cli/cli/releases/latest?foo=1#top")
    eq("relpage.latest.kind", GitHubUrl.Kind.RELEASE_PAGE, releasePage.kind)
    eq("relpage.latest.ref", null, releasePage.ref)
    val releaseTag = GitHubUrl.parse("https://github.com/cli/cli/releases/tag/v2.50.0/")
    eq("relpage.tag.kind", GitHubUrl.Kind.RELEASE_PAGE, releaseTag.kind)
    eq("relpage.tag.ref", "v2.50.0", releaseTag.ref)
    eq("relpage.root.kind", GitHubUrl.Kind.RELEASE_PAGE, GitHubUrl.parse("https://github.com/cli/cli/releases").kind)

    val archive = GitHubUrl.parse("https://github.com/torvalds/linux/archive/refs/tags/v6.0.zip")
    eq("archive.kind", GitHubUrl.Kind.ARCHIVE, archive.kind)
    eq("archive.path", "linux-v6.0.zip", archive.path)
    eq("archive.ref", "refs/tags/v6.0.zip", archive.ref)
    eq("archive.cap", "release", LinkBuilder.capabilityFor(archive))

    val codeload = GitHubUrl.parse("https://codeload.github.com/owner/repo/tar.gz/refs/tags/v1.0?token=secret")
    eq("codeload.kind", GitHubUrl.Kind.ARCHIVE, codeload.kind)
    eq("codeload.path", "repo-v1.0.tar.gz", codeload.path)
    eq("codeload.ref", "refs/tags/v1.0", codeload.ref)
    check("codeload.no.query", !codeload.original.contains("token"), codeload.original)

    val rawWithQuery = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/README?token=abc#x")
    check("raw.no.query", !rawWithQuery.original.contains("token") && !rawWithQuery.original.contains("#"), rawWithQuery.original)
    eq("raw.withquery.path", "README", rawWithQuery.path)

    val repo = GitHubUrl.parse("https://github.com/octocat/Hello-World.git")
    eq("repo.kind", GitHubUrl.Kind.REPO, repo.kind)
    eq("repo.name", "Hello-World", repo.repo)

    val author = GitHubUrl.parse("https://github.com/mihsian77?tab=repositories")
    eq("author.kind", GitHubUrl.Kind.AUTHOR, author.kind)
    eq("author.owner", "mihsian77", author.owner)
    eq("author.trailing", GitHubUrl.Kind.AUTHOR, GitHubUrl.parse("https://github.com/mihsian77/").kind)
    eq("raw.short", GitHubUrl.Kind.UNKNOWN, GitHubUrl.parse("https://raw.githubusercontent.com/octocat").kind)

    eq("direct.other.host", GitHubUrl.Kind.DIRECT, GitHubUrl.parse("https://example.com/foo").kind)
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

    // 节点加速命令：按节点模板和能力生成，不支持的节点不出空命令
    val rawCmds = NodeCommand.build("https://gh.example.com", "{node_url}/{github_url}", listOf("raw", "clone"))
    eq("cmd.generic.count", 2, rawCmds.size)
    eq(
        "cmd.generic.curl",
        "curl -L \"https://gh.example.com/https://raw.githubusercontent.com/OWNER/REPO/REF/FILE\" -o FILE",
        rawCmds[0].text,
    )
    eq("cmd.generic.git", "git clone \"https://gh.example.com/https://github.com/OWNER/REPO.git\"", rawCmds[1].text)
    val jsdCmds = NodeCommand.build(
        "https://cdn.jsdelivr.net", "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}", listOf("raw"),
    )
    eq("cmd.jsd.count", 1, jsdCmds.size)
    eq("cmd.jsd.curl", "curl -L \"https://cdn.jsdelivr.net/gh/OWNER/REPO@REF/FILE\" -o FILE", jsdCmds[0].text)
    val relCmds = NodeCommand.build("https://gh.example.com", null, listOf("release"))
    eq("cmd.release.count", 1, relCmds.size)
    eq(
        "cmd.release.curl",
        "curl -L \"https://gh.example.com/https://github.com/OWNER/REPO/releases/download/TAG/FILE\" -o FILE",
        relCmds[0].text,
    )
    eq("cmd.api.empty", 0, NodeCommand.build("https://gh.example.com", null, listOf("api")).size)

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
    val favBase = FavoriteCheck.repo(null, null, "v1", "v1")
    eq("fav.baseline.tag", "v1", favBase.knownTag)
    eq("fav.baseline.release", "v1", favBase.knownReleaseTag)
    eq("fav.baseline.updates", emptyList<String>(), favBase.updates)
    eq("fav.tag.only", listOf("新 tag v2"), FavoriteCheck.repo("v1", "v1", "v2", "v1").updates)
    eq("fav.release.new", listOf("新发布 v2"), FavoriteCheck.repo("v1", "v1", "v2", "v2").updates)
    eq("fav.no.change", emptyList<String>(), FavoriteCheck.repo("v1", "v1", "v1", "v1").updates)
    eq("fav.tag.null", null, FavoriteCheck.repo(null, null, null, "v1").knownTag)
    eq("fav.release.baseline", "v1", FavoriteCheck.repo(null, null, null, "v1").knownReleaseTag)

    // Release 与 tag 解析
    val relJson = json.parseToJsonElement(
        """
        [{"tag_name":"v1.2","published_at":"2026-12-01T00:00:00Z","prerelease":true,
          "assets":[{"name":"app.apk","size":1234,"browser_download_url":"https://github.com/a/b/releases/download/v1.2/app.apk",
                     "digest":"sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"},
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
    eq("rel.asset.digest", "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", rels[0].assets[0].digest)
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

    val fullInfo = GitHubApi.parseRepoInfo(
        json.parseToJsonElement(
            """{"full_name":"a/b","description":"d","stargazers_count":7,"pushed_at":"2026-12-01T00:00:00Z","language":"Kotlin","license":{"spdx_id":"NOASSERTION"},"forks_count":3,"fork":true,"default_branch":"main","topics":["android","proxy"],"archived":true,"private":false,"visibility":"public","homepage":"https://example.com","updated_at":"2026-12-02T00:00:00Z","open_issues_count":4,"parent":{"full_name":"up/stream"}}"""
        ),
        "a/b",
    )
    eq("info.license.noassertion", null, fullInfo?.license)
    eq("info.topics", listOf("android", "proxy"), fullInfo?.topics)
    eq("info.archived", true, fullInfo?.archived)
    eq("info.homepage", "https://example.com", fullInfo?.homepage)
    eq("info.updated", "2026-12-02T00:00:00Z", fullInfo?.updatedAt)
    eq("info.issues", 4, fullInfo?.openIssues)
    eq("info.parent", "up/stream", fullInfo?.parentFullName)
    eq("info.public", true, fullInfo?.isPublic)
    val privateInfo = GitHubApi.parseRepoInfo(
        json.parseToJsonElement("""{"full_name":"p/r","private":true,"visibility":"private"}"""),
        "p/r",
    )
    eq("info.private", false, privateInfo?.isPublic)
    val internalInfo = GitHubApi.parseRepoInfo(
        json.parseToJsonElement("""{"full_name":"p/i","private":true,"visibility":"internal"}"""),
        "p/i",
    )
    eq("info.internal", false, internalInfo?.isPublic)
    val privateFlagOnly = GitHubApi.parseRepoInfo(
        json.parseToJsonElement("""{"full_name":"p/f","private":true}"""),
        "p/f",
    )
    eq("info.private_flag", false, privateFlagOnly?.isPublic)
    val publicNoVisibility = GitHubApi.parseRepoInfo(
        json.parseToJsonElement("""{"full_name":"p/pub","private":false}"""),
        "p/pub",
    )
    eq("info.public_default", true, publicNoVisibility?.isPublic)

    val profile = GitHubApi.parseUserProfile(
        json.parseToJsonElement(
            """{"login":"octocat","name":"The Octocat","avatar_url":"https://avatars.githubusercontent.com/u/1","bio":"Cat","html_url":"https://github.com/octocat","email":"private@example.com"}"""
        ),
        "octocat",
    )
    eq("user.login", "octocat", profile?.login)
    eq("user.name", "The Octocat", profile?.name)
    eq("user.avatar", "https://avatars.githubusercontent.com/u/1", profile?.avatarUrl)
    eq("user.bio", "Cat", profile?.bio)
    eq("user.html", "https://github.com/octocat", profile?.htmlUrl)
    eq("user.org.false", false, profile?.isOrganization)
    val orgProfile = GitHubApi.parseUserProfile(
        json.parseToJsonElement("""{"login":"WinNative-Emu","type":"Organization","html_url":"https://github.com/WinNative-Emu"}"""),
        "WinNative-Emu",
    )
    eq("user.org.true", true, orgProfile?.isOrganization)
    eq("user.bad", null, GitHubApi.parseUserProfile(json.parseToJsonElement("[]"), "octocat"))

    // 带 token 时只能直连，不能把 Authorization 交给第三方镜像节点
    val epsTok = listOf(GitHubApi.ApiEndpoint("n1", "https://mirror.example"))
    eq("token.endpoints.empty", emptyList<GitHubApi.ApiEndpoint>(), GitHubApi.endpointsFor("ghp_x", epsTok))
    eq("token.endpoints.keep", epsTok, GitHubApi.endpointsFor(null, epsTok))
    eq("token.endpoints.blank", epsTok, GitHubApi.endpointsFor("  ", epsTok))

    // 翻译：切块、响应解析、实体还原、失败降级
    val chunks = Translator.chunk("line one\nline two", 12)
    eq("tr.chunk.lines", listOf("line one", "line two"), chunks)
    val longChunks = Translator.chunk("a".repeat(25), 10)
    eq("tr.chunk.long.count", 3, longChunks.size)
    check("tr.chunk.long.size", longChunks.all { it.length <= 10 }, longChunks.toString())
    eq(
        "tr.mymemory.json",
        "你好",
        Translator.parseMyMemory("""{"responseStatus":200,"responseData":{"translatedText":"你好"}}"""),
    )
    eq(
        "tr.mymemory.quota",
        null,
        Translator.parseMyMemory("""{"responseStatus":429,"responseData":{"translatedText":"MYMEMORY WARNING: limit"}}"""),
    )
    eq(
        "tr.google.json",
        "你好世界",
        Translator.parseGoogle("""[[["你好","hello ",null,null,10],["世界","world",null,null,10]],null,"en"]"""),
    )
    eq("tr.google.bad", null, Translator.parseGoogle("not json"))
    eq("tr.entities", "it's \"ok\" & <tag>", Translator.decodeEntities("it&#39;s &quot;ok&quot; &amp; &lt;tag&gt;"))
    eq("tr.fail", null, Translator.translateToZh("hello", providers = listOf({ null }, { throw RuntimeException("x") })))
    eq("tr.fallback", "你好", Translator.translateToZh("hello", providers = listOf({ null }, { "你好" })))
    eq("tr.empty", null, Translator.translateToZh("   ", providers = listOf({ "x" })))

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
        """{"fetch_path":"https://raw.githubusercontent.com/x/y/main/mirrors.json","nodes":[
           {"id":"slow","url":"https://slow","latency_ms":300},
           {"id":"fast","url":"https://fast/","latency_ms":50}]}"""
    )
    val urls = PoolRefresh.fetchUrls(bootForFetch)
    eq("pool.fetch.order", "https://fast/https://raw.githubusercontent.com/x/y/main/mirrors.json", urls[0])
    eq("pool.fetch.tail", "https://raw.githubusercontent.com/x/y/main/mirrors.json", urls.last())
    eq("pool.fetch.count", 3, urls.size)
    val bootNeutral = BootstrapLoader.parse(
        """{"fetch_path":"https://mirrorhub-feedback.netlify.app/v1/data/mirrors.json","nodes":[
           {"id":"fast","url":"https://fast","latency_ms":50}]}"""
    )
    eq(
        "pool.fetch.neutral.direct",
        listOf("https://mirrorhub-feedback.netlify.app/v1/data/mirrors.json"),
        PoolRefresh.fetchUrls(bootNeutral),
    )

    // 接口节点：跳过连不上的，限制尝试数量
    val epsPool = (1..8).map { GitHubApi.ApiEndpoint("n$it", "https://n$it") }
    eq("api.live.limit", 6, GitHubApi.liveEndpoints(epsPool, emptySet()).size)
    eq("api.live.skip", listOf("https://n2", "https://n3"), GitHubApi.liveEndpoints(epsPool, setOf("https://n1")).take(2).map { it.base })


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

    // 按需续翻批次：下一批从 nextPage 接着翻，失败停在原页不跳页
    val b500 = GitHubApi.collectPageBatch(startPage = 1, maxPages = 5, perPage = 100) { List(100) { "x" } }
    eq("batch.capped.size", 500, b500.items.size)
    eq("batch.capped.next", 6, b500.nextPage)
    eq("batch.capped.hasMore", true, b500.hasMore)
    eq("batch.capped.failed", false, b500.failed)
    val bNext = GitHubApi.collectPageBatch(startPage = 6, maxPages = 5, perPage = 100) { page ->
        when (page) { 6 -> List(100) { "a$it" }; 7 -> List(13) { "b$it" }; else -> null }
    }
    eq("batch.next.size", 113, bNext.items.size)
    eq("batch.next.page", 8, bNext.nextPage)
    eq("batch.next.hasMore", false, bNext.hasMore)
    eq("batch.next.failed", false, bNext.failed)
    val bFailMid = GitHubApi.collectPageBatch(startPage = 11, maxPages = 5, perPage = 100) { page ->
        if (page == 11) List(100) { "y" } else null
    }
    eq("batch.mid.keep", 100, bFailMid.items.size)
    eq("batch.mid.next", 12, bFailMid.nextPage)
    eq("batch.mid.hasMore", true, bFailMid.hasMore)
    eq("batch.mid.failed", true, bFailMid.failed)
    val bFailFirst = GitHubApi.collectPageBatch<String>(startPage = 11, maxPages = 5, perPage = 100) { null }
    eq("batch.first.empty", 0, bFailFirst.items.size)
    eq("batch.first.next", 11, bFailFirst.nextPage)
    eq("batch.first.hasMore", true, bFailFirst.hasMore)
    eq("batch.first.failed", true, bFailFirst.failed)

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
    eq("abi.arm64", "arm64", AssetGroup.abiOf("app-arm64-v8a.apk"))
    eq("abi.x64", "x64", AssetGroup.abiOf("tool-x86_64-linux.tar.gz"))
    eq("abi.x86", "x86", AssetGroup.abiOf("tool-i686.exe"))
    eq("abi.none", null, AssetGroup.abiOf("app-release.apk"))
    eq(
        "asset.platforms",
        listOf("Android", "Windows", "源码"),
        AssetGroup.platforms(
            listOf(
                GitHubApi.ReleaseAsset("a.apk", 1, "u"),
                GitHubApi.ReleaseAsset("source.zip", 1, "u"),
                GitHubApi.ReleaseAsset("b.exe", 1, "u"),
            )
        ),
    )
    val apkSingle = listOf(GitHubApi.ReleaseAsset("app-release.apk", 1, "u"))
    eq("asset.rec.single", setOf("app-release.apk"), AssetGroup.recommendedNames(apkSingle, listOf("arm64")))
    val apkMulti = listOf(
        GitHubApi.ReleaseAsset("app-arm64-v8a.apk", 1, "u"),
        GitHubApi.ReleaseAsset("app-armeabi-v7a.apk", 1, "u"),
        GitHubApi.ReleaseAsset("tool-x86_64.zip", 1, "u"),
    )
    eq("asset.rec.arm64", setOf("app-arm64-v8a.apk"), AssetGroup.recommendedNames(apkMulti, listOf("arm64")))
    eq("asset.rec.universal", setOf("app-universal.apk", "app-arm64.apk"), AssetGroup.recommendedNames(
        listOf(GitHubApi.ReleaseAsset("app-universal.apk", 1, "u"), GitHubApi.ReleaseAsset("app-arm64.apk", 1, "u")),
        listOf("arm64"),
    ))
    eq("asset.rec.empty", emptySet<String>(), AssetGroup.recommendedNames(apkSingle, emptyList()))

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
    val longName = DownloadFiles.sanitize("a".repeat(180) + ".apk")
    check("name.long.ext", longName.length <= 120 && longName.endsWith(".apk") && longName.startsWith("aaa"), longName)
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
    eq("probe.socket", "网络连接中断", ProbeFailure.label("SocketException"))
    eq("probe.generic", "网络异常，没拿到结果", ProbeFailure.label("CustomIOException"))
    eq("probe.speed_short", "测速样本不足，速度未计入", ProbeFailure.label("speed_sample_short"))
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
    eq("dl.sha.label", "文件校验没过（SHA-256 与发布摘要不一致）", DownloadFailure.label("node-x: sha256_mismatch"))
    eq("dl.route.label", "node-x：文件校验没过（SHA-256 与发布摘要不一致）", DownloadFailure.routeLabel("node-x: sha256_mismatch"))
    eq("dl.route.http", "node-a：镜像上没有这个文件（404）", DownloadFailure.routeLabel("node-a: IOException HTTP 404"))
    eq("dl.node.direct", "直连 GitHub", DownloadFailure.nodeDisplayName(Downloader.DIRECT_ID))
    eq("dl.node.blank", "直连", DownloadFailure.nodeDisplayName(null))
    eq("dl.node.named", "node-a", DownloadFailure.nodeDisplayName("node-a"))
    eq("dl.route.direct", "直连 GitHub：镜像上没有这个文件（404）", DownloadFailure.routeLabel("direct: IOException HTTP 404"))
    eq("dl.size.label", "传输长度不完整，重试可续传", DownloadFailure.label("node-a: size_mismatch"))
    val abcDigest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    eq("hash.abc", abcDigest, FileHash.sha256("abc".toByteArray()))
    eq("hash.norm", abcDigest, FileHash.normalizeSha256("sha256:${abcDigest.uppercase()}"))
    eq("hash.norm.bare", abcDigest, FileHash.normalizeSha256(abcDigest))
    eq("hash.norm.bad", null, FileHash.normalizeSha256("md5:$abcDigest"))
    eq("hash.norm.blank", null, FileHash.normalizeSha256(" "))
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
    eq("repo.public", true, parsed?.isPublic)
    val privateItem = GitHubApi.parseRepoItem(
        Json.parseToJsonElement("""{"full_name":"p/r","private":true,"visibility":"private"}""")
    )
    eq("repo.private_item", false, privateItem?.isPublic)
    val internalItem = GitHubApi.parseRepoItem(
        Json.parseToJsonElement("""{"full_name":"p/i","private":false,"visibility":"internal"}""")
    )
    eq("repo.internal_item", false, internalItem?.isPublic)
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
    eq("probe.score.latency", 100L, probeScore(ProbeRank(true, 100, null)))
    eq("probe.score.fast", 600L, probeScore(ProbeRank(true, 100, 512L * 1024L)))
    val speedCands = listOf(
        Candidate("a", "a.example", latencyMs = 100),
        Candidate("b", "b.example", latencyMs = 100),
        Candidate("c", "c.example", latencyMs = 50),
    )
    eq(
        "rank.speed.score",
        listOf("a", "b", "c"),
        rankCandidatesForDownload(
            speedCands,
            mapOf(
                "a" to ProbeRank(true, 100, null),
                "b" to ProbeRank(true, 100, 1024L * 1024L),
                "c" to ProbeRank(true, 50, 100L * 1024L),
            ),
        ).map { it.id },
    )
    // 分段异常与未测节点的分档：仅单流可用排在未测前，伪 Range 排在未测后，服务端 range_ok=false 靠后
    val tierCands = listOf(
        Candidate("normal", "n.example", rangeOk = true),
        Candidate("badstatus", "b.example", rangeOk = true),
        Candidate("unknown-ok", "u1.example", rangeOk = true),
        Candidate("unknown-null", "u2.example"),
        Candidate("fake", "f.example", rangeOk = true),
        Candidate("serverbad", "s.example", rangeOk = false),
        Candidate("local-ok-serverbad", "l.example", rangeOk = false),
        Candidate("failed", "x.example", rangeOk = true),
    )
    eq(
        "rank.tiers",
        listOf("normal", "badstatus", "unknown-ok", "unknown-null", "fake", "local-ok-serverbad", "serverbad", "failed"),
        rankCandidatesForDownload(
            tierCands,
            mapOf(
                "normal" to ProbeRank(true, 200, 512 * 1024, null),
                "badstatus" to ProbeRank(true, 10, null, "speed_bad_status"),
                "fake" to ProbeRank(true, 10, null, "bad_content_range"),
                "local-ok-serverbad" to ProbeRank(true, 5, 512 * 1024, null),
                "failed" to ProbeRank(false, null),
            ),
        ).map { it.id },
    )
    val parsedMirrors = json.decodeFromString<Mirrors>(
        """{"nodes":[{"id":"m1","url":"u","apex":"example.com","range_ok":true,"range_error":null,"release_range_ok":false,"release_range_error":"status_200"}]}"""
    )
    val mirrorCand = parsedMirrors.toCandidates().single()
    check(
        "mirrors.range.fields",
        mirrorCand.apex == "example.com" && mirrorCand.rangeOk == true && mirrorCand.releaseRangeOk == false &&
            mirrorCand.releaseRangeError == "status_200",
        mirrorCand.toString(),
    )
    val searchRepos = GitHubApi.parseSearchRepos(
        json.parseToJsonElement("""{"items":[{"full_name":"a/b","description":"demo"},{"x":1}]}""")
    )
    eq("search.repos.count", 1, searchRepos?.items?.size)
    eq("search.repos.name", "a/b", searchRepos?.items?.firstOrNull()?.fullName)
    eq("search.repos.bad", null, GitHubApi.parseSearchRepos(json.parseToJsonElement("""{"x":1}""")))
    val searchUsers = GitHubApi.parseSearchUsers(
        json.parseToJsonElement("""{"items":[{"login":"octocat","avatar_url":"u","type":"User"},{"login":"WinNative-Emu","avatar_url":"o","type":"Organization"},{"x":1}]}""")
    )
    eq("search.users.count", 2, searchUsers?.items?.size)
    eq("search.users.login", "octocat", searchUsers?.items?.firstOrNull()?.login)
    eq("search.users.org", true, searchUsers?.items?.lastOrNull()?.isOrganization)
    eq("search.users.bad", null, GitHubApi.parseSearchUsers(json.parseToJsonElement("""[]""")))
    val pagedSearch = GitHubApi.parseSearchRepos(
        json.parseToJsonElement("""{"total_count":45,"items":[{"full_name":"a/b"}]}"""), page = 1, perPage = 20,
    )
    eq("search.repos.more", true, pagedSearch?.truncated)
    val lastSearch = GitHubApi.parseSearchRepos(
        json.parseToJsonElement("""{"total_count":45,"items":[{"full_name":"a/b"}]}"""), page = 3, perPage = 20,
    )
    eq("search.repos.last", false, lastSearch?.truncated)
    val cappedSearch = GitHubApi.parseSearchRepos(
        json.parseToJsonElement("""{"total_count":5000,"items":[{"full_name":"a/b"}]}"""), page = 10, perPage = 100,
    )
    eq("search.repos.cap", false, cappedSearch?.truncated)

    // HTTP 响应体上限：不能把第三方镜像返回的超大内容整个读进内存
    eq("http.limit.ok", "abc", HttpLimits.readText(java.io.ByteArrayInputStream("abc".toByteArray()), 3))
    check(
        "http.limit.over",
        runCatching { HttpLimits.readText(java.io.ByteArrayInputStream("abcd".toByteArray()), 3) }
            .exceptionOrNull() is HttpLimits.TooLargeException,
    )

    // 测速失败但有旧延迟：排最后且延迟清空

    // 下载器：本地 HTTP 服务模拟 404、超时、慢响应，验证不重试、连续 4xx 早停和取消能断开阻塞中的连接
    run {
        val dir = java.nio.file.Files.createTempDirectory("mirrorhub-dl-test").toFile()
        val big = ByteArray(2_500_000) { (it % 251).toByte() }
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val hits = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
        val slowRangeMode = java.util.concurrent.atomic.AtomicBoolean(true)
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
                    path.contains("/badsha/") -> {
                        val b = "evil".toByteArray()
                        ex.sendResponseHeaders(200, b.size.toLong())
                        ex.responseBody.use { it.write(b) }
                    }
                    path.contains("/halfbroken/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        val m = Regex("bytes=(\\d+)-(\\d*)").find(range.orEmpty())
                        if (range != null && m != null) {
                            val s = m.groupValues[1].toLong()
                            val requestedEnd = m.groupValues[2].toLongOrNull() ?: (big.size - 1L)
                            val e = minOf(requestedEnd, big.size - 1L)
                            if (s == 0L && s <= e) {
                                val len = (e - s + 1).toInt()
                                ex.responseHeaders.add("Content-Range", "bytes $s-$e/${big.size}")
                                ex.sendResponseHeaders(206, len.toLong())
                                ex.responseBody.use { it.write(big, 0, len) }
                            } else {
                                Thread.sleep(300)
                                ex.sendResponseHeaders(500, -1)
                            }
                        } else {
                            ex.sendResponseHeaders(500, -1)
                        }
                    }
                    path.contains("/rangedfail/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        if (range == "bytes=0-0") {
                            ex.responseHeaders.add("Content-Range", "bytes 0-0/${big.size}")
                            ex.sendResponseHeaders(206, 1)
                            ex.responseBody.use { it.write(big, 0, 1) }
                        } else {
                            ex.sendResponseHeaders(500, -1)
                        }
                    }
                    path.contains("/etagchange/") -> {
                        val b = "hello".toByteArray()
                        val range = ex.requestHeaders.getFirst("Range")
                        val m = Regex("bytes=(\\d+)-").find(range.orEmpty())
                        if (range != null && m != null) {
                            val s = m.groupValues[1].toInt()
                            if (s < b.size) {
                                ex.responseHeaders.add("Content-Range", "bytes $s-${b.size - 1}/${b.size}")
                                ex.responseHeaders.add("ETag", "\"v2\"")
                                ex.sendResponseHeaders(206, (b.size - s).toLong())
                                ex.responseBody.use { it.write(b, s, b.size - s) }
                            } else {
                                ex.sendResponseHeaders(416, -1)
                            }
                        } else {
                            ex.responseHeaders.add("ETag", "\"v2\"")
                            ex.sendResponseHeaders(200, b.size.toLong())
                            ex.responseBody.use { it.write(b) }
                        }
                    }
                    path.contains("/slowranged/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        val m = Regex("bytes=(\\d+)-(\\d*)").find(range.orEmpty())
                        if (range != null && m != null) {
                            val s = m.groupValues[1].toInt()
                            val requestedEnd = m.groupValues[2].toLongOrNull() ?: (big.size - 1L)
                            val e = minOf(requestedEnd, big.size - 1L).toInt()
                            if (s > e || s >= big.size) {
                                ex.sendResponseHeaders(416, -1)
                            } else {
                                val len = e - s + 1
                                ex.responseHeaders.add("Content-Range", "bytes $s-$e/${big.size}")
                                ex.responseHeaders.add("ETag", "\"v1\"")
                                ex.sendResponseHeaders(206, len.toLong())
                                ex.responseBody.use { out ->
                                    var off = s
                                    var remain = len
                                    while (remain > 0) {
                                        val n = minOf(65536, remain)
                                        out.write(big, off, n)
                                        out.flush()
                                        off += n
                                        remain -= n
                                        if (slowRangeMode.get()) Thread.sleep(120)
                                    }
                                }
                            }
                        } else {
                            ex.responseHeaders.add("ETag", "\"v1\"")
                            ex.sendResponseHeaders(200, big.size.toLong())
                            ex.responseBody.use { it.write(big) }
                        }
                    }
                    path.contains("/directbad/") -> {
                        ex.sendResponseHeaders(503, -1)
                    }
                    path.contains("/directbig/") || path.contains("/directprobebad/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        val m = Regex("bytes=(\\d+)-(\\d*)").find(range.orEmpty())
                        if (path.contains("/directprobebad/") && range == "bytes=0-0") {
                            ex.sendResponseHeaders(503, -1)
                        } else if (range != null && m != null) {
                            val s = m.groupValues[1].toLong()
                            val requestedEnd = m.groupValues[2].toLongOrNull() ?: (big.size - 1L)
                            val e = minOf(requestedEnd, big.size - 1L)
                            val len = (e - s + 1).toInt()
                            ex.responseHeaders.add("Content-Range", "bytes $s-$e/${big.size}")
                            ex.sendResponseHeaders(206, len.toLong())
                            ex.responseBody.use { it.write(big, s.toInt(), len) }
                        } else {
                            ex.sendResponseHeaders(200, big.size.toLong())
                            ex.responseBody.use { it.write(big) }
                        }
                    }
                    path.contains("/raceslow/") || path.contains("/racefast/") ||
                        path.contains("/shard1/") || path.contains("/shard2/") ||
                        path.contains("/shardslowprobe/") || path.contains("/shardweak/") -> {
                        val etag = when {
                            path.contains("/race") -> "\"race\""
                            path.contains("/shardweak/") -> "W/\"shared\""
                            else -> "\"shared\""
                        }
                        val range = ex.requestHeaders.getFirst("Range")
                        if (range == "bytes=0-0" && path.contains("/raceslow/")) Thread.sleep(1200)
                        if (range == "bytes=0-0" && path.contains("/shardslowprobe/")) Thread.sleep(30)
                        val m = Regex("bytes=(\\d+)-(\\d*)").find(range.orEmpty())
                        if (range != null && m != null) {
                            val s = m.groupValues[1].toLong()
                            val requestedEnd = m.groupValues[2].toLongOrNull() ?: (big.size - 1L)
                            val e = minOf(requestedEnd, big.size - 1L)
                            val len = (e - s + 1).toInt()
                            ex.responseHeaders.add("Content-Range", "bytes $s-$e/${big.size}")
                            ex.responseHeaders.add("ETag", etag)
                            ex.sendResponseHeaders(206, len.toLong())
                            ex.responseBody.use { it.write(big, s.toInt(), len) }
                        } else {
                            ex.responseHeaders.add("ETag", etag)
                            ex.sendResponseHeaders(200, big.size.toLong())
                            ex.responseBody.use { it.write(big) }
                        }
                    }
                    path.contains("/shardbad/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        if (range == "bytes=0-0") {
                            ex.responseHeaders.add("Content-Range", "bytes 0-0/${big.size}")
                            ex.responseHeaders.add("ETag", "\"shared\"")
                            ex.sendResponseHeaders(206, 1)
                            ex.responseBody.use { it.write(big, 0, 1) }
                        } else {
                            ex.sendResponseHeaders(500, -1)
                        }
                    }
                    path.contains("/ranged/") || path.contains("/rangedslowprobe/") || path.contains("/norange/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        if (path.contains("/rangedslowprobe/") && range == "bytes=0-0") Thread.sleep(600)
                        val m = Regex("bytes=(\\d+)-(\\d*)").find(range.orEmpty())
                        if (range != null && m != null && (path.contains("/ranged/") || path.contains("/rangedslowprobe/"))) {
                            val s = m.groupValues[1].toLong()
                            val requestedEnd = m.groupValues[2].toLongOrNull() ?: (big.size - 1L)
                            val e = minOf(requestedEnd, big.size - 1L)
                            if (s > e) {
                                ex.sendResponseHeaders(416, -1)
                            } else {
                                val len = (e - s + 1).toInt()
                                ex.responseHeaders.add("Content-Range", "bytes $s-$e/${big.size}")
                                ex.sendResponseHeaders(206, len.toLong())
                                ex.responseBody.use { it.write(big, s.toInt(), len) }
                            }
                        } else {
                            ex.sendResponseHeaders(200, big.size.toLong())
                            ex.responseBody.use { it.write(big) }
                        }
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
        val rawOk = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/ok.txt")
        fun cand(id: String) = Candidate(id, "http://127.0.0.1:$port/$id", "http://127.0.0.1:$port/$id/{path}", apex = id)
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
            // 摘要：没有发布摘要时也记录实算值
            val digestOk = FileHash.sha256("ok".toByteArray())
            val plain = Downloader.download(rawOk, listOf(cand("plain")), File(dir, "plain.part"), timeoutMs = 2000)
            eq("dl.sha.plain.ok", true, plain.ok)
            eq("dl.sha.plain.value", digestOk, plain.sha256)
            // 摘要对不上：删掉这份文件，继续换下一个节点，最后用对的节点成功
            val checked = Downloader.download(
                rawOk, listOf(cand("badsha"), cand("good")), File(dir, "checked.part"),
                timeoutMs = 2000, expectedSha256 = "sha256:$digestOk",
            )
            eq("dl.sha.checked.ok", true, checked.ok)
            eq("dl.sha.checked.node", "good", checked.nodeId)
            eq("dl.sha.checked.value", digestOk, checked.sha256)
            eq("dl.sha.checked.tried", 2, checked.nodesTried)
            eq("dl.sha.checked.content", "ok", File(dir, "checked.part").readText())
            eq("dl.sha.checked.route", listOf("badsha: sha256_mismatch"), checked.errors)
            // 所有节点摘要都不对：失败并清掉校验不过的文件
            val mismatch = Downloader.download(
                rawOk, listOf(cand("badsha")), File(dir, "mismatch.part"),
                timeoutMs = 2000, expectedSha256 = digestOk,
            )
            eq("dl.sha.mismatch.ok", false, mismatch.ok)
            eq("dl.sha.mismatch.file", false, File(dir, "mismatch.part").exists())
            eq(
                "dl.sha.mismatch.sum",
                "文件校验没过（SHA-256 与发布摘要不一致）",
                DownloadFailure.summary(mismatch.errors, mismatch.nodesTried, mismatch.error),
            )

            // 多连接 Range：探针 + 4 段并发，拼出的文件必须逐字节一致
            val rawBig = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/big.bin")
            val bigDigest = FileHash.sha256(big)
            val lastTotal = java.util.concurrent.atomic.AtomicReference<Long?>(null)
            val multiProgress = java.util.concurrent.atomic.AtomicLong(0)
            val multi = Downloader.download(
                rawBig, listOf(cand("ranged")), File(dir, "multi.bin"),
                timeoutMs = 5000, connections = 4,
                onProgress = { bytes, total ->
                    multiProgress.set(bytes)
                    lastTotal.set(total)
                },
            )
            eq("dl.multi.ok", true, multi.ok)
            eq("dl.multi.bytes", big.size.toLong(), multi.bytes)
            check("dl.multi.content", File(dir, "multi.bin").readBytes().contentEquals(big))
            eq("dl.multi.sha", bigDigest, multi.sha256)
            check(
                "dl.multi.hits",
                (hits["/ranged/big.bin"]?.get() ?: 0) >= 5,
                "hits=${hits["/ranged/big.bin"]?.get()}",
            )
            eq("dl.multi.progress", big.size.toLong(), multiProgress.get())
            eq("dl.multi.total", big.size.toLong(), lastTotal.get())

            // 多连接暂停后保留分块进度，继续时从各段已下位置续传
            val slowFlag = java.util.concurrent.atomic.AtomicBoolean(false)
            Thread {
                Thread.sleep(350)
                slowFlag.set(true)
            }.apply { isDaemon = true; start() }
            val slowPart = File(dir, "slowmulti.bin.part")
            val slowMulti = Downloader.download(
                rawBig, listOf(cand("slowranged")), slowPart,
                timeoutMs = 5000, connections = 4, shouldCancel = { slowFlag.get() },
            )
            eq("dl.multi.pause.cancelled", true, slowMulti.cancelled)
            eq("dl.multi.pause.resumable", true, slowMulti.resumable)
            check(
                "dl.multi.pause.partial",
                slowMulti.bytes > 0L && slowMulti.bytes < big.size.toLong(),
                "bytes=${slowMulti.bytes}",
            )
            eq("dl.multi.pause.bytes", slowMulti.bytes, DownloadFiles.resumableBytes(slowPart))
            check("dl.multi.pause.partfile", slowPart.length() == big.size.toLong(), "len=${slowPart.length()}")
            val pausedMeta = DownloadFiles.readMeta(slowPart)
            check(
                "dl.multi.pause.meta",
                pausedMeta?.chunks?.size == 4 && pausedMeta.chunks.sumOf { it.done } == slowMulti.bytes,
                pausedMeta?.chunks?.toString() ?: "null",
            )
            slowRangeMode.set(false)
            val resumeFirst = java.util.concurrent.atomic.AtomicLong(-1)
            val resumed = Downloader.download(
                rawBig, listOf(cand("slowranged")), slowPart,
                timeoutMs = 5000, connections = 4,
                onProgress = { bytes, _ -> if (resumeFirst.get() < 0) resumeFirst.set(bytes) },
            )
            eq("dl.multi.resume.ok", true, resumed.ok)
            eq("dl.multi.resume.first", slowMulti.bytes, resumeFirst.get())
            eq("dl.multi.resume.bytes", big.size.toLong(), resumed.bytes)
            check("dl.multi.resume.content", slowPart.readBytes().contentEquals(big))
            val resumedMeta = DownloadFiles.readMeta(slowPart)
            check(
                "dl.multi.resume.meta",
                resumedMeta?.chunks?.size == 4 && resumedMeta.chunks.sumOf { it.done } == big.size.toLong(),
                resumedMeta?.chunks?.toString() ?: "null",
            )

            // 多节点竞速：首选节点探测慢时不等它，直接选先返回的可用节点
            val raceStart = System.currentTimeMillis()
            val raced = Downloader.download(
                rawBig, listOf(cand("raceslow"), cand("racefast")), File(dir, "raced.bin"),
                timeoutMs = 5000, connections = 4,
            )
            val raceElapsed = System.currentTimeMillis() - raceStart
            eq("dl.race.ok", true, raced.ok)
            eq("dl.race.node", "racefast", raced.nodeId)
            check("dl.race.fast", raceElapsed < 1200, "elapsed=$raceElapsed")
            check(
                "dl.race.slow.only.probe",
                (hits["/raceslow/big.bin"]?.get() ?: 0) <= 2,
                "hits=${hits["/raceslow/big.bin"]?.get()}",
            )
            check("dl.race.content", File(dir, "raced.bin").readBytes().contentEquals(big))

            // 同 apex 的镜像只占一个竞速名额：首个慢探针会阻塞，不会由第二个快节点抢走
            val sameApexSlow = cand("raceslow").copy(apex = "same.example")
            val sameApexFast = cand("racefast").copy(apex = "same.example")
            val beforeSameFast = hits["/racefast/big.bin"]?.get() ?: 0
            val sameApex = Downloader.download(
                rawBig, listOf(sameApexSlow, sameApexFast), File(dir, "sameapex.bin"),
                timeoutMs = 5000, connections = 4,
            )
            eq("dl.apex.same.node", "raceslow", sameApex.nodeId)
            eq("dl.apex.same.content", true, File(dir, "sameapex.bin").readBytes().contentEquals(big))
            eq("dl.apex.same.fast.hits", beforeSameFast, hits["/racefast/big.bin"]?.get() ?: 0)

            // 只有一个镜像时直连也参与首连竞速：直连先返回合法 Range 就直接选直连
            val directBigUrl = "http://127.0.0.1:$port/directbig/big.bin"
            val directRaceStart = System.currentTimeMillis()
            val beforeSlow = hits["/raceslow/big.bin"]?.get() ?: 0
            val directRace = Downloader.download(
                rawBig, listOf(cand("raceslow")), File(dir, "directrace.bin"),
                timeoutMs = 5000, connections = 4, directUrl = directBigUrl,
            )
            val directRaceElapsed = System.currentTimeMillis() - directRaceStart
            eq("dl.directrace.ok", true, directRace.ok)
            eq("dl.directrace.node", Downloader.DIRECT_ID, directRace.nodeId)
            check("dl.directrace.content", File(dir, "directrace.bin").readBytes().contentEquals(big))
            check("dl.directrace.fast", directRaceElapsed < 1200, "elapsed=$directRaceElapsed")
            check(
                "dl.directrace.mirror.probe.only",
                (hits["/raceslow/big.bin"]?.get() ?: 0) - beforeSlow <= 1,
                "hits=${(hits["/raceslow/big.bin"]?.get() ?: 0) - beforeSlow}",
            )

            // 直连探测失败时记录原因并回退镜像
            val directBadUrl = "http://127.0.0.1:$port/directbad/big.bin"
            val directFallback = Downloader.download(
                rawBig, listOf(cand("ranged")), File(dir, "directfallback.bin"),
                timeoutMs = 5000, connections = 4, directUrl = directBadUrl,
            )
            eq("dl.directfallback.ok", true, directFallback.ok)
            eq("dl.directfallback.node", "ranged", directFallback.nodeId)
            check("dl.directfallback.content", File(dir, "directfallback.bin").readBytes().contentEquals(big))
            check(
                "dl.directfallback.route",
                directFallback.errors.singleOrNull()?.startsWith("direct:") == true &&
                    directFallback.errors.single().contains("HTTP 503"),
                directFallback.errors.toString(),
            )

            // 直连探测失败不能把源站从兜底队列里删掉：镜像下载失败后仍应回退直连
            val directProbeBadUrl = "http://127.0.0.1:$port/directprobebad/big.bin"
            val directProbeFallback = Downloader.download(
                rawBig, listOf(cand("rangedfail")), File(dir, "directprobefallback.bin"),
                timeoutMs = 5000, connections = 4, directUrl = directProbeBadUrl, attemptsPerNode = 1,
            )
            eq("dl.directprobe.fallback.ok", true, directProbeFallback.ok)
            eq("dl.directprobe.fallback.node", Downloader.DIRECT_ID, directProbeFallback.nodeId)
            check(
                "dl.directprobe.fallback.content",
                File(dir, "directprobefallback.bin").readBytes().contentEquals(big),
            )
            check(
                "dl.directprobe.fallback.errors",
                directProbeFallback.errors.any { it.startsWith("direct:") && it.contains("HTTP 503") } &&
                    directProbeFallback.errors.any { it.startsWith("rangedfail:") },
                directProbeFallback.errors.toString(),
            )

            // 同大小 + 强 ETag 一致时跨节点分片，两个节点都实际参与下载
            val sharded = Downloader.download(
                rawBig, listOf(cand("shard1"), cand("shard2")), File(dir, "sharded.bin"),
                timeoutMs = 5000, connections = 4,
            )
            val shardHits1 = hits["/shard1/big.bin"]?.get() ?: 0
            val shardHits2 = hits["/shard2/big.bin"]?.get() ?: 0
            eq("dl.shard.ok", true, sharded.ok)
            eq("dl.shard.sha", bigDigest, sharded.sha256)
            check("dl.shard.content", File(dir, "sharded.bin").readBytes().contentEquals(big))
            check("dl.shard.both", shardHits1 >= 2 && shardHits2 >= 2, "h1=$shardHits1 h2=$shardHits2")

            // 弱 ETag 不能证明分片来自同一版本，只走单节点多连接
            val weakBefore1 = hits["/shard1/big.bin"]?.get() ?: 0
            val weakBefore2 = hits["/shardweak/big.bin"]?.get() ?: 0
            val weak = Downloader.download(
                rawBig, listOf(cand("shard1"), cand("shardweak")), File(dir, "weak.bin"),
                timeoutMs = 5000, connections = 4,
            )
            eq("dl.weak.ok", true, weak.ok)
            check("dl.weak.content", File(dir, "weak.bin").readBytes().contentEquals(big))
            val weakHits1 = (hits["/shard1/big.bin"]?.get() ?: 0) - weakBefore1
            val weakHits2 = (hits["/shardweak/big.bin"]?.get() ?: 0) - weakBefore2
            check(
                "dl.weak.single.node",
                weakHits1 >= 1 && weakHits2 >= 1 && minOf(weakHits1, weakHits2) <= 1,
                "h1=$weakHits1 h2=$weakHits2",
            )

            // 分片节点中途失败：未完成分片从已写入位置换同 ETag 节点续传，不丢弃已完成分片
            val slowProbeShard = Candidate(
                "shard1", "http://127.0.0.1:$port/shardslowprobe",
                "http://127.0.0.1:$port/shardslowprobe/{path}", apex = "shardslowprobe",
            )
            val shardFail = Downloader.download(
                rawBig, listOf(cand("shardbad"), slowProbeShard), File(dir, "shardfail.bin"),
                timeoutMs = 5000, connections = 4, attemptsPerNode = 1,
            )
            eq("dl.shard.retry.ok", true, shardFail.ok)
            eq("dl.shard.retry.node", "shardbad", shardFail.nodeId)
            check("dl.shard.retry.content", File(dir, "shardfail.bin").readBytes().contentEquals(big))
            check(
                "dl.shard.retry.route",
                shardFail.errors.any { it.startsWith("shardbad:") && it.contains("HTTP 500") },
                shardFail.errors.toString(),
            )

            // 服务器不支持 Range：探测到 200 后回退单流，不重复下多份
            val noRange = Downloader.download(
                rawBig, listOf(cand("norange")), File(dir, "norange.bin"),
                timeoutMs = 5000, connections = 4,
            )
            eq("dl.norange.ok", true, noRange.ok)
            check("dl.norange.content", File(dir, "norange.bin").readBytes().contentEquals(big))
            eq("dl.norange.hits", 2, hits["/norange/big.bin"]?.get())

            // 分块中途失败：删掉半成品并换下一个节点成功
            val slowProbeRanged = Candidate(
                "ranged", "http://127.0.0.1:$port/rangedslowprobe",
                "http://127.0.0.1:$port/rangedslowprobe/{path}", apex = "rangedslowprobe",
            )
            val failMulti = Downloader.download(
                rawBig, listOf(cand("rangedfail"), slowProbeRanged), File(dir, "failmulti.bin"),
                timeoutMs = 5000, connections = 4, attemptsPerNode = 1,
            )
            eq("dl.multi.fallback.ok", true, failMulti.ok)
            eq("dl.multi.fallback.node", "ranged", failMulti.nodeId)
            check(
                "dl.multi.fallback.route",
                failMulti.errors.singleOrNull()?.startsWith("rangedfail:") == true &&
                    failMulti.errors.single().contains("HTTP 500"),
                failMulti.errors.toString(),
            )
            check("dl.multi.fallback.content", File(dir, "failmulti.bin").readBytes().contentEquals(big))

            // 分块中途失败：保留已写入分片的 .part.meta，换节点后从断点续传完成
            val halfPart = File(dir, "half.bin.part")
            val halfFail = Downloader.download(
                rawBig, listOf(cand("halfbroken")), halfPart,
                timeoutMs = 5000, connections = 4, attemptsPerNode = 1,
            )
            eq("dl.multi.keep.failed", false, halfFail.ok)
            val keptBytes = DownloadFiles.resumableBytes(halfPart)
            check("dl.multi.keep.bytes", keptBytes > 0L, "kept=$keptBytes")
            check("dl.multi.keep.meta", DownloadFiles.readMeta(halfPart)?.chunks?.any { it.done > 0 } == true, "meta missing")
            val halfResume = Downloader.download(
                rawBig, listOf(cand("ranged")), halfPart,
                timeoutMs = 5000, connections = 4, attemptsPerNode = 1,
            )
            eq("dl.multi.keep.resume.ok", true, halfResume.ok)
            check("dl.multi.keep.resume.content", halfPart.readBytes().contentEquals(big))
            val halfMeta = DownloadFiles.readMeta(halfPart)
            check(
                "dl.multi.keep.resume.meta",
                halfMeta?.chunks?.sumOf { it.done } == big.size.toLong(),
                halfMeta?.chunks?.toString() ?: "null",
            )

            // 直连兜底：镜像失败后从源站直连成功
            val directUrl = "http://127.0.0.1:$port/direct/ok.txt"
            val directFile = File(dir, "direct.part")
            val direct = Downloader.download(
                rawMissing, listOf(cand("m1")), directFile, timeoutMs = 2000, directUrl = directUrl,
            )
            eq("dl.direct.ok", true, direct.ok)
            eq("dl.direct.node", Downloader.DIRECT_ID, direct.nodeId)
            eq("dl.direct.tried", 2, direct.nodesTried)
            eq("dl.direct.content", "ok", directFile.readText())
            check("dl.direct.route", direct.errors.singleOrNull()?.contains("m1:") == true, direct.errors.toString())
            check("dl.direct.finish", DownloadFiles.finish(directFile, File(dir, "direct-final.bin")))
            eq("dl.direct.meta.clean", null, DownloadFiles.readMeta(directFile))
            // 连续 5 个镜像 404 后不浪费剩余镜像，直接跳到直连兜底
            val skipDirectFile = File(dir, "skip-direct.part")
            val skipDirect = Downloader.download(
                rawMissing, (1..8).map { cand("s$it") }, skipDirectFile,
                timeoutMs = 2000, directUrl = directUrl,
            )
            eq("dl.direct.skip.ok", true, skipDirect.ok)
            eq("dl.direct.skip.node", Downloader.DIRECT_ID, skipDirect.nodeId)
            eq("dl.direct.skip.tried", 6, skipDirect.nodesTried)
            eq("dl.direct.skip.hits5", 5, (1..5).sumOf { hits["/s$it/missing.txt"]?.get() ?: 0 })
            eq("dl.direct.skip.hits678", 0, (6..8).sumOf { hits["/s$it/missing.txt"]?.get() ?: 0 })
            val directOnlyFile = File(dir, "direct-only.part")
            val directOnly = Downloader.download(
                rawOk, emptyList(), directOnlyFile, timeoutMs = 2000, directUrl = directUrl,
            )
            eq("dl.direct.only.ok", true, directOnly.ok)
            eq("dl.direct.only.node", Downloader.DIRECT_ID, directOnly.nodeId)
            eq("dl.direct.only.tried", 1, directOnly.nodesTried)
            eq("dl.direct.only.content", "ok", directOnlyFile.readText())
            val none = Downloader.download(rawOk, emptyList(), File(dir, "none.part"), timeoutMs = 2000)
            eq("dl.none.ok", false, none.ok)
            eq("dl.none.error", "没有可用节点", none.error)

            // .part 绑定：来源不同的旧片段和元数据被丢弃后重下
            val stale = File(dir, "stale.part").apply { writeText("OLD") }
            DownloadFiles.writeMeta(
                stale,
                PartMeta(
                    url = "https://github.com/old/old/releases/download/v1/app.apk",
                    expectedSha256 = "0".repeat(64),
                    totalBytes = 3L,
                    etag = "\"v1\"",
                ),
            )
            val staleDl = Downloader.download(
                rawOk, listOf(cand("good")), stale, timeoutMs = 2000, expectedSha256 = digestOk,
            )
            eq("dl.meta.stale.ok", true, staleDl.ok)
            eq("dl.meta.stale.content", "ok", stale.readText())
            check("dl.meta.stale.finish", DownloadFiles.finish(stale, File(dir, "stale-final.bin")))
            eq("dl.meta.stale.clean", null, DownloadFiles.readMeta(stale))

            // 续传时 ETag 变了：不能把两个版本拼起来，丢弃旧片段后重下一次成功
            val helloDigest = FileHash.sha256("hello".toByteArray())
            val etagFile = File(dir, "etag.part")
            etagFile.writeText("he")
            DownloadFiles.writeMeta(
                etagFile,
                PartMeta(url = rawOk.original, expectedSha256 = helloDigest, totalBytes = 5L, etag = "\"v1\""),
            )
            val etagDl = Downloader.download(
                rawOk, listOf(cand("etagchange")), etagFile, timeoutMs = 2000, expectedSha256 = helloDigest,
            )
            eq("dl.etag.ok", true, etagDl.ok)
            eq("dl.etag.content", "hello", etagFile.readText())
            check("dl.etag.rerequest", (hits["/etagchange/ok.txt"]?.get() ?: 0) >= 2, "hits=${hits["/etagchange/ok.txt"]?.get()}")

            // DownloadFiles 元数据：来源/摘要/大小/ETag 核对与队列预留文件名
            val metaDir = File(dir, "meta").apply { mkdirs() }
            val metaTarget = File(metaDir, "app.apk").apply { writeText("old") }
            eq(
                "files.target.reserved",
                "app (2).apk",
                DownloadFiles.targetFile(metaDir, "app.apk", setOf("app.apk", "app (1).apk")).name,
            )
            val part = DownloadFiles.partFile(metaTarget)
            val metaSha = FileHash.sha256("hello".toByteArray())
            part.writeBytes(ByteArray(5))
            check("files.prepare.untracked", !DownloadFiles.preparePart(part, rawOk.original, metaSha))
            check("files.prepare.discarded", !part.exists())
            check("files.meta.exists", DownloadFiles.metaFile(part).isFile)
            part.writeBytes(ByteArray(5))
            DownloadFiles.recordResponse(part, 100L, "\"e1\"")
            check("files.compatible", DownloadFiles.isCompatible(part, rawOk.original, metaSha))
            check("files.compatible.url", !DownloadFiles.isCompatible(part, "https://github.com/other/app", metaSha))
            check(
                "files.compatible.sha",
                !DownloadFiles.isCompatible(part, rawOk.original, FileHash.sha256("other".toByteArray())),
            )
            check("files.prepare.resume", DownloadFiles.preparePart(part, rawOk.original, metaSha))
            check("files.part.kept", part.exists() && part.length() == 5L)
            check("files.append.size", !DownloadFiles.canAppend(part, 101L, "\"e1\""))
            check("files.append.etag", !DownloadFiles.canAppend(part, 100L, "\"e2\""))
            check("files.append.ok", DownloadFiles.canAppend(part, 100L, "\"e1\""))
            check("files.finish.ok", DownloadFiles.finish(part, metaTarget))
            check("files.finish.moved", metaTarget.exists() && metaTarget.length() == 5L && !part.exists())
            check("files.finish.meta.gone", !DownloadFiles.metaFile(part).exists())

            // 机器可读凭证：字段用下划线名，校验重新算本地文件
            val okDigest = FileHash.sha256("ok".toByteArray())
            val plainFile = File(dir, "plain.part")
            val receipt = DownloadReceipt(
                title = "plain.part",
                url = "https://raw.githubusercontent.com/octocat/Hello-World/master/ok.txt",
                localPath = plainFile.absolutePath,
                bytes = plainFile.length(),
                nodeId = "plain",
                time = 1700000000000,
                sha256 = okDigest,
                expectedSha256 = okDigest,
                route = listOf("bad: sha256_mismatch"),
                status = "verified_digest",
            )
            val encoded = Receipts.encode(receipt)
            check(
                "receipt.json.fields",
                encoded.contains("\"schema_version\"") && encoded.contains("\"local_path\"") &&
                    encoded.contains("\"expected_sha256\""),
                encoded,
            )
            eq("receipt.roundtrip", receipt, Receipts.parse(encoded))
            eq("receipt.verify.ok", true, Receipts.verify(receipt).ok)
            eq("receipt.verify.reason.ok", "ok", Receipts.verify(receipt).reason)
            eq("receipt.verify.missing", "missing_file", Receipts.verify(receipt.copy(localPath = File(dir, "nope").absolutePath)).reason)
            val wrongSize = File(dir, "wrong-size.txt").apply { writeText("ok!") }
            eq("receipt.verify.size", "size_mismatch", Receipts.verify(receipt.copy(localPath = wrongSize.absolutePath)).reason)
            val tampered = File(dir, "tampered.txt").apply { writeText("no") }
            val tamperedCheck = Receipts.verify(receipt.copy(localPath = tampered.absolutePath))
            eq("receipt.verify.sha.reason", "sha256_mismatch", tamperedCheck.reason)
            eq("receipt.verify.sha.actual", FileHash.sha256("no".toByteArray()), tamperedCheck.actualSha256)
            eq(
                "receipt.verify.digest",
                "digest_mismatch",
                Receipts.verify(receipt.copy(expectedSha256 = "0".repeat(64))).reason,
            )
            eq("receipt.verify.no.sha", "receipt_no_sha256", Receipts.verify(receipt.copy(sha256 = null)).reason)
        } finally {
            server.stop(0)
            pool.shutdownNow()
            dir.deleteRecursively()
        }
    }

    // tag sha 与批量日期匹配：20 个之后的 tag 不靠逐条查
    val tagRefs = GitHubApi.parseTagRefs(
        json.parseToJsonElement(
            """[{"name":"v2","commit":{"sha":"222"}},{"name":"v1","commit":{"sha":"111"}},{"name":"bad"}]"""
        )
    )
    eq("tags.names", listOf("v2", "v1", "bad"), tagRefs.map { it.name })
    eq("tags.sha", listOf("222", "111", null), tagRefs.map { it.sha })
    val commitMetas = GitHubApi.parseCommitDates(
        json.parseToJsonElement(
            """[{"sha":"222","commit":{"committer":{"date":"2026-12-02T00:00:00Z"}}},
                {"sha":"111","commit":{"author":{"date":"2026-12-01T00:00:00Z"}}},
                {"sha":"bad"}]"""
        )
    )
    eq("commits.count", 2, commitMetas.size)
    val commitMap = commitMetas.associate { it.sha to it.date }
    eq(
        "tags.match",
        mapOf("v2" to "2026-12-02T00:00:00Z", "v1" to "2026-12-01T00:00:00Z"),
        GitHubApi.matchTagDates(tagRefs, commitMap),
    )
    eq("tags.match.miss", emptyMap<String, String>(), GitHubApi.matchTagDates(tagRefs, mapOf("zzz" to "x")))
    eq("cool.zero", true, GitHubApi.shouldCoolEndpoint(0))
    eq("cool.5xx", true, GitHubApi.shouldCoolEndpoint(503))
    eq("cool.403", false, GitHubApi.shouldCoolEndpoint(403))
    eq("cool.429", false, GitHubApi.shouldCoolEndpoint(429))
    eq("cool.404", false, GitHubApi.shouldCoolEndpoint(404))

    // 版本搜索也匹配 Release 说明和资产名
    val searchable = listOf(
        GitHubApi.VersionEntry(
            "v2", true, "2026-12-02T00:00:00Z", false, "Added ARM64 build",
            listOf(GitHubApi.ReleaseAsset("mirrorhub-linux-x64.tar.gz", 1, "u")), "z", "t",
        ),
        GitHubApi.VersionEntry(
            "v1", true, "2026-12-01T00:00:00Z", false, "Fix crash",
            listOf(GitHubApi.ReleaseAsset("mirrorhub-android.apk", 1, "u")), "z", "t",
        ),
    )
    eq("filter.notes", listOf("v2"), VersionFilter.apply(searchable, "arm64", VersionFilter.ALL).map { it.tag })
    eq("filter.asset", listOf("v1"), VersionFilter.apply(searchable, "ANDROID.APK", VersionFilter.ALL).map { it.tag })
    eq("filter.search.miss", 0, VersionFilter.apply(searchable, "nothing", VersionFilter.ALL).size)

    // 下载目录临时片段：队列引用的不动，只挑孤儿；正式文件不算片段
    run {
        val d = File(System.getProperty("java.io.tmpdir"), "mirrorhub-sidecar-${System.nanoTime()}").apply { mkdirs() }
        try {
            val keepTarget = File(d, "keep.apk")
            val keepPart = DownloadFiles.partFile(keepTarget).apply { writeText("p") }
            val keepMeta = DownloadFiles.metaFile(keepPart).apply { writeText("m") }
            val keepTmp = File(d, "${keepMeta.name}.tmp").apply { writeText("t") }
            val orphanPart = DownloadFiles.partFile(File(d, "old.apk")).apply { writeText("old") }
            val orphanMeta = DownloadFiles.metaFile(orphanPart).apply { writeText("oldmeta") }
            val orphanTmp = File(d, "${orphanMeta.name}.tmp").apply { writeText("oldtmp") }
            val finished = File(d, "done.apk").apply { writeText("done") }
            val orphans = DownloadFiles.orphanSidecars(d, listOf(keepTarget))
            eq("sidecar.orphans", listOf(orphanPart.name, orphanMeta.name, orphanTmp.name).sorted(), orphans.map { it.name })
            check("sidecar.keep.unreferenced",
                keepPart !in orphans && keepMeta !in orphans && keepTmp !in orphans && finished !in orphans)
        } finally {
            d.deleteRecursively()
        }
    }

    // 节点清单验签：真实密钥测试向量 + 篡改/缺签名拒绝
    run {
        val msg = "mirrorhub-ed25519-test-vector"
        val sig = "sVUU4E5vTVGiWFacVIQEZ94OgBv9XaVEDXeh7l8tMbambd4V0ED3khsDcwAxfCQTrzHSgxLY+NvlxC016bFwBA=="
        check("sig.ed25519.vector", NodeSignature.verify(msg, sig))
        check("sig.ed25519.tampered.msg", !NodeSignature.verify("$msg!", sig))
        check("sig.ed25519.tampered.sig", !NodeSignature.verify(msg, sig.dropLast(4) + "AAAA"))
        check("sig.ed25519.bad.base64", !NodeSignature.verify(msg, "not base64!"))
        check("sig.ed25519.empty", !NodeSignature.verify(msg, null) && !NodeSignature.verify(msg, ""))
        // RFC 8032 测试向量（空消息 / 单字节 / 双字节）覆盖不同公钥与消息
        check(
            "sig.ed25519.rfc1",
            NodeSignature.verify(
                "",
                "5VZDAMNgrHKQhuLMgG6CioSHfx645dl02HPgZSJJAVVfuIIVkKM7rMYeOXAc+bRr0lv18FlbviRlUUFDjnoQCw==",
                "11qYAYKxCrfVS/7TyWQHOg7hcvPapiMlrwIaaPcHURo=",
            ),
        )
        check(
            "sig.ed25519.rfc2",
            NodeSignature.verify(
                "r",
                "kqAJqfDUyrhyDoILX2QlQKKye1QWUD+Ps3YiI+vbadoIWsHkPhWZbkWPNhPQ8R2MOHsurrQwKu6wDSkWErsMAA==",
                "PUAXw+hDiVqStwqnTRt+vJyYLM8uxJaMwM1V8Sr0Zgw=",
            ),
        )
        check(
            "sig.ed25519.rfc3",
            NodeSignature.verify(
                byteArrayOf(0xaf.toByte(), 0x82.toByte()),
                "YpHWV97sJAJIJ+acOr4BowzlSKKEdDpEXjaA19taw6wY/5tTjRbykK5n92CYTcZZSnwV6XFu0o3AJ77O6h7ECg==",
                "/FHNjmIYoaONpH7QAjDwWAgW7RO6MwOsXeuRFUiQgCU=",
            ),
        )
        eq("sig.url.json", "https://x.test/a/mirrors.sig?x=1", PoolRefresh.signatureUrl("https://x.test/a/mirrors.json?x=1"))
        eq("sig.url.proxy", "https://node.test/https://raw.test/mirrors.sig", PoolRefresh.signatureUrl("https://node.test/https://raw.test/mirrors.json"))
        check("sig.snapshot.invalid", !PoolRefresh.verifySnapshot("""{"nodes":[{"id":"x"}]}""", sig))
    }

    // 诊断摘要：外部错误里的链接、凭据和绝对路径必须脱敏
    run {
        val rawDiag = "失败 https://github.com/a/b?token=abc /storage/emulated/0/Download/x.apk C:\\Users\\me\\x.apk ghp_secret123456 token=xyz"
        val red = Diagnostics.redact(rawDiag)
        check("diag.redact.url", !red.contains("http") && !red.contains("token=abc"), red)
        check("diag.redact.path", !red.contains("emulated") && !red.contains("Users"), red)
        check("diag.redact.token", !red.contains("ghp_") && !red.contains("token=xyz"), red)
        val summary = Diagnostics.build(
            Diagnostics.Input(
                appVersion = "0.2.0",
                versionCode = 2,
                androidApi = 34,
                abis = listOf("arm64-v8a"),
                nodesTotal = 5,
                nodesOnline = 4,
                nodesFailed = 1,
                nodesMeasured = 4,
                refreshRegistered = false,
                refreshError = "登记失败 /data/user/0/com.mirrorhub.android/x https://example.com/a?access_token=secret",
                wifiOnly = true,
                wifiWaiting = true,
                onWifi = false,
                queueRunning = 0,
                queueQueued = 1,
                queuePaused = 2,
                queueWifiPaused = 2,
                recentFailures = listOf("cli.apk：镜像失败 https://x.test/a?token=q ghp_abcdef123456"),
                translationCount = 3,
                tokenSaved = true,
            )
        )
        check("diag.has.version", summary.contains("应用：0.2.0（2）") && summary.contains("Android API 34") && summary.contains("arm64-v8a"))
        check("diag.has.network", summary.contains("仅 Wi-Fi 开") && summary.contains("等待 Wi-Fi 是") && summary.contains("等待 Wi-Fi 2"))
        check(
            "diag.no.secret",
            !summary.contains("secret") && !summary.contains("ghp_") && !summary.contains("/data/user"),
        )
        check("diag.has.failure", summary.contains("最近失败：") && summary.contains("cli.apk"))
        eq("diag.bytes", "1.0 KB", Diagnostics.formatBytes(1024))
        eq("diag.progress.mb", "112.3 MB", Diagnostics.formatProgressBytes(117_775_723))
        eq("diag.progress.kb", "1 KB", Diagnostics.formatProgressBytes(1024))
        eq("diag.progress.kb2", "735 KB", Diagnostics.formatProgressBytes(752_207))
        eq("diag.progress.b", "500 B", Diagnostics.formatProgressBytes(500))
    }

    // GitHubApi：README、Token 校验、版本比较、应用更新解析
    run {
        fun b64(text: String) = java.util.Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(text.toByteArray())
        val readmeEl = Json.parseToJsonElement("""{"encoding":"base64","content":"${b64("  # Hello\r\nMirrorHub\r\n")}"}""")
        eq("api.readme.text", "# Hello\nMirrorHub", GitHubApi.parseReadme(readmeEl))
        eq("api.readme.nonbase64", null, GitHubApi.parseReadme(Json.parseToJsonElement("""{"encoding":"none","content":"abc"}""")))
        val longReadme = GitHubApi.parseReadme(Json.parseToJsonElement("""{"encoding":"base64","content":"${b64("x".repeat(400))}"}"""), maxChars = 200)
        check("api.readme.trim", longReadme != null && longReadme.endsWith("…（README 较长，只显示前面部分）") && longReadme.length < 230, longReadme?.takeLast(30) ?: "null")

        val tok = GitHubApi.parseTokenResult(200, """{"login":"octocat"}""", 5000, 4999)
        check("api.token.ok", tok.ok && tok.login == "octocat" && tok.limit == 5000 && tok.remaining == 4999, tok.toString())
        check("api.token.401", !GitHubApi.parseTokenResult(401, "{}", null, null).ok && GitHubApi.parseTokenResult(401, "{}", null, null).message!!.contains("401"))
        check("api.token.0", GitHubApi.parseTokenResult(0, null, null, null).message!!.contains("网络"))
        check("api.token.403", !GitHubApi.parseTokenResult(403, "{}", null, null).ok)

        check("api.ver.patch", GitHubApi.compareVersions("0.3.1", "0.3.0") > 0)
        check("api.ver.multi", GitHubApi.compareVersions("0.3.10", "0.3.9") > 0)
        check("api.ver.minor", GitHubApi.compareVersions("v0.4.0", "0.3.99") > 0)
        check("api.ver.same", GitHubApi.compareVersions("0.3.1", "0.3.1") == 0)
        check("api.ver.pre", GitHubApi.compareVersions("0.4.0-beta", "0.4.0") < 0)
        check("api.ver.newer", GitHubApi.isNewerVersion("v0.3.2", "0.3.1"))
        check("api.ver.notnewer", !GitHubApi.isNewerVersion("v0.3.1", "0.3.1"))
        check("api.ver.blank", !GitHubApi.isNewerVersion(null, "0.3.1"))

        val relEl = Json.parseToJsonElement(
            """{"draft":false,"tag_name":"v0.3.2","body":"更新说明","html_url":"https://github.com/mihsian77/MirrorHub/releases/tag/v0.3.2","assets":[{"name":"other.zip","size":10,"browser_download_url":"https://x/other.zip"},{"name":"mirrorhub-0.3.2.apk","size":123456,"browser_download_url":"https://x/m.apk","digest":"sha256:abcd"}]}"""
        )
        val upd = GitHubApi.parseAppUpdate(relEl)
        check(
            "api.update.parse",
            upd != null && upd.version == "0.3.2" && upd.assetName == "mirrorhub-0.3.2.apk" && upd.assetSize == 123456L &&
                upd.digest == "sha256:abcd" && upd.notes == "更新说明" && upd.htmlUrl!!.endsWith("v0.3.2"),
            upd.toString(),
        )
        val draftEl = Json.parseToJsonElement("""{"draft":true,"tag_name":"v0.3.2","assets":[{"name":"mirrorhub-0.3.2.apk","size":1,"browser_download_url":"https://x/m.apk"}]}""")
        eq("api.update.draft", null, GitHubApi.parseAppUpdate(draftEl))
        val noApk = Json.parseToJsonElement("""{"draft":false,"tag_name":"v0.3.2","assets":[{"name":"src.tar.gz","size":1,"browser_download_url":"https://x/s"}]}""")
        eq("api.update.noapk", null, GitHubApi.parseAppUpdate(noApk))
    }

    // 0.4.0 回归：续传 Content-Range/短读校验、元数据写入失败、空间预检字节数、测速样本校验
    run {
        val dir = java.nio.file.Files.createTempDirectory("mirrorhub-040-test").toFile()
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val hits = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
        val pool = java.util.concurrent.Executors.newCachedThreadPool()
        server.executor = pool
        server.createContext("/") { ex ->
            val path = ex.requestURI.path
            hits.computeIfAbsent(path) { java.util.concurrent.atomic.AtomicInteger() }.incrementAndGet()
            try {
                when {
                    path.contains("/short/") -> {
                        // 声明 10 字节只写 4 字节并关闭，触发客户端短读检测
                        ex.sendResponseHeaders(200, 10)
                        ex.responseBody.use { it.write("hell".toByteArray()) }
                        ex.close()
                    }
                    path.contains("/wrongrange/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        val body = "hello".toByteArray()
                        if (range != null) {
                            ex.responseHeaders.add("Content-Range", "bytes 0-4/5")
                            ex.sendResponseHeaders(206, body.size.toLong())
                        } else {
                            ex.sendResponseHeaders(200, body.size.toLong())
                        }
                        ex.responseBody.use { it.write(body) }
                    }
                    path.contains("/partialrange/") -> {
                        val body = "hel".toByteArray()
                        ex.responseHeaders.add("Content-Range", "bytes 0-2/5")
                        ex.sendResponseHeaders(206, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                    path.contains("/malformed/") -> {
                        val body = "hello".toByteArray()
                        ex.sendResponseHeaders(206, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                    path.contains("/unknownrange/") -> {
                        val body = "hello".toByteArray()
                        ex.responseHeaders.add("Content-Range", "bytes 0-4/*")
                        ex.sendResponseHeaders(206, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                    path.contains("/goodrange/") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        val m = Regex("bytes=(\\d+)-").find(range.orEmpty())
                        val start = if (range != null && m != null) m.groupValues[1].toInt() else 0
                        if (range != null && (m == null || start >= 5)) {
                            ex.sendResponseHeaders(416, -1)
                        } else {
                            val body = "hello".toByteArray()
                            if (range != null) {
                                ex.responseHeaders.add("Content-Range", "bytes $start-4/5")
                                ex.responseHeaders.add("ETag", "\"e1\"")
                                ex.sendResponseHeaders(206, (5 - start).toLong())
                                ex.responseBody.use { it.write(body, start, 5 - start) }
                            } else {
                                ex.responseHeaders.add("ETag", "\"e1\"")
                                ex.sendResponseHeaders(200, body.size.toLong())
                                ex.responseBody.use { it.write(body) }
                            }
                        }
                    }
                    path.endsWith("/README") -> {
                        val body = "Hello World!".toByteArray()
                        ex.sendResponseHeaders(200, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                    path.endsWith("/MAINTAINERS") -> {
                        val range = ex.requestHeaders.getFirst("Range")
                        val len = (Regex("bytes=0-(\\d+)").find(range.orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 1023) + 1
                        val head = if (path.contains("/htmlspeed/")) "<html><body>blocked</body></html>" else "MAINTAINERS\n"
                        val body = head.repeat((len + head.length - 1) / head.length).toByteArray().copyOf(len)
                        if (path.contains("/statusspeed/")) {
                            ex.sendResponseHeaders(200, body.size.toLong())
                        } else {
                            ex.responseHeaders.add("Content-Range", "bytes 0-${len - 1}/4096")
                            ex.sendResponseHeaders(206, body.size.toLong())
                        }
                        ex.responseBody.use { it.write(body) }
                    }
                    else -> {
                        val body = "ok".toByteArray()
                        ex.sendResponseHeaders(200, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                }
            } catch (_: Exception) {
            }
        }
        server.start()
        val port = server.address.port
        val rawOk = GitHubUrl.parse("https://raw.githubusercontent.com/octocat/Hello-World/master/ok.txt")
        fun cand(id: String, mode: String = id) = Candidate(id, "http://127.0.0.1:$port/$mode", "http://127.0.0.1:$port/$mode/{path}", apex = id)
        try {
            // 伪 Content-Range 不重试同一节点，也不丢弃已有 .part；换节点后从原进度续传
            val wrongRange = File(dir, "wrongrange.part")
            wrongRange.writeText("he")
            DownloadFiles.writeMeta(wrongRange, PartMeta(url = rawOk.original, totalBytes = 5L, etag = "\"e1\""))
            val wrong = Downloader.download(rawOk, listOf(cand("wrongrange")), wrongRange, timeoutMs = 2000)
            eq("dl040.wrongrange.ok", false, wrong.ok)
            eq("dl040.wrongrange.content", "he", wrongRange.readText())
            eq("dl040.wrongrange.hits", 1, hits["/wrongrange/ok.txt"]?.get())
            check("dl040.wrongrange.meta", DownloadFiles.readMeta(wrongRange)?.totalBytes == 5L)
            check("dl040.wrongrange.reason", wrong.errors.any { it.contains("bad_content_range") }, wrong.errors.toString())
            val resumedRange = Downloader.download(
                rawOk, listOf(cand("wrongrange"), cand("goodrange")), wrongRange, timeoutMs = 2000,
            )
            eq("dl040.wrongrange.resume.ok", true, resumedRange.ok)
            eq("dl040.wrongrange.resume.node", "goodrange", resumedRange.nodeId)
            eq("dl040.wrongrange.resume.content", "hello", wrongRange.readText())
            eq("dl040.wrongrange.resume.hits", 2, hits["/wrongrange/ok.txt"]?.get())
            eq("dl040.wrongrange.resume.goodhits", 1, hits["/goodrange/ok.txt"]?.get())

            // Release 资产大小与响应总长不符：直接判分段异常，不按单流写出错文件
            val expectedBad = Downloader.download(
                rawOk, listOf(cand("wrongrange")), File(dir, "expected.part"), timeoutMs = 2000, expectedBytes = 4,
            )
            eq("dl040.expected.ok", false, expectedBad.ok)
            check("dl040.expected.reason", expectedBad.errors.any { it.contains("bad_content_range") }, expectedBad.errors.toString())
            check("dl040.expected.nofile", !File(dir, "expected.part").exists())
            val expectedBadMulti = Downloader.download(
                rawOk, listOf(cand("wrongrange")), File(dir, "expectedmulti.part"),
                timeoutMs = 2000, connections = 4, expectedBytes = 4,
            )
            eq("dl040.expectedmulti.ok", false, expectedBadMulti.ok)
            check(
                "dl040.expectedmulti.reason",
                expectedBadMulti.errors.any { it.contains("bad_content_range") },
                expectedBadMulti.errors.toString(),
            )

            // 短读/截断：不能没有摘要就判成功
            val shortDl = Downloader.download(rawOk, listOf(cand("short")), File(dir, "short.part"), timeoutMs = 2000)
            eq("dl040.short.ok", false, shortDl.ok)
            check("dl040.short.reason", shortDl.errors.isNotEmpty(), shortDl.errors.toString())

            // 206 缺 Content-Range 或只给半段：不能按成功收尾
            val malformed = Downloader.download(rawOk, listOf(cand("malformed")), File(dir, "malformed.part"), timeoutMs = 2000)
            eq("dl040.malformed.ok", false, malformed.ok)
            val partial = Downloader.download(rawOk, listOf(cand("partialrange")), File(dir, "partial.part"), timeoutMs = 2000)
            eq("dl040.partial.ok", false, partial.ok)
            check("dl040.partial.reason", partial.errors.any { it.contains("partial_content_range") }, partial.errors.toString())
            val unknown = Downloader.download(rawOk, listOf(cand("unknownrange")), File(dir, "unknown.part"), timeoutMs = 2000)
            eq("dl040.unknownrange.ok", false, unknown.ok)

            // 测速样本校验：206+Content-Range+非 HTML 才计速
            val probeBase = "http://127.0.0.1:$port"
            val okProbe = kotlinx.coroutines.runBlocking {
                Prober.probeAll(
                    listOf(Candidate("ok", "$probeBase/ok", "$probeBase/ok/{path}")),
                    timeoutMs = 1000, measureSpeed = true, speedBytes = 1024,
                )
            }.single()
            check("probe040.ok", okProbe.ok && okProbe.speedError == null && okProbe.speedSampleBytes == 1024L, okProbe.toString())
            val htmlProbe = kotlinx.coroutines.runBlocking {
                Prober.probeAll(
                    listOf(Candidate("htmlspeed", "$probeBase/htmlspeed", "$probeBase/htmlspeed/{path}")),
                    timeoutMs = 1000, measureSpeed = true, speedBytes = 1024,
                )
            }.single()
            eq("probe040.html", "content_mismatch", htmlProbe.speedError)
            val statusProbe = kotlinx.coroutines.runBlocking {
                Prober.probeAll(
                    listOf(Candidate("statusspeed", "$probeBase/statusspeed", "$probeBase/statusspeed/{path}")),
                    timeoutMs = 1000, measureSpeed = true, speedBytes = 1024,
                )
            }.single()
            eq("probe040.status", "speed_bad_status", statusProbe.speedError)

            // 预分配多连接 .part：空间预检应看分段 done 之和，不是文件长度
            val prealloc = File(dir, "prealloc.part")
            RandomAccessFile(prealloc, "rw").use { it.setLength(1000) }
            DownloadFiles.writeMeta(
                prealloc,
                PartMeta(totalBytes = 1000, chunks = listOf(PartChunk(0, 499, 10), PartChunk(500, 999, 20))),
            )
            eq("files040.resumable", 30L, DownloadFiles.resumableBytes(prealloc))
            check("files040.savechunks.fail", !DownloadFiles.saveChunks(File(dir, "missing.part"), listOf(PartChunk())))
            val blocker = File(dir, "blocker").apply { writeText("x") }
            check("files040.writemeta.fail", !DownloadFiles.writeMeta(File(blocker, "x.part"), PartMeta()))
            val replacePart = File(dir, "replace.part").apply { writeText("x") }
            DownloadFiles.writeMeta(replacePart, PartMeta(url = "u", totalBytes = 99L, etag = "\"old\""))
            check("files040.replace", DownloadFiles.recordResponse(replacePart, null, null, replace = true))
            val replaced = DownloadFiles.readMeta(replacePart)
            check("files040.replace.cleared", replaced?.totalBytes == null && replaced?.etag == null, replaced.toString())
        } finally {
            server.stop(0)
            pool.shutdownNow()
            dir.deleteRecursively()
        }
    }

    // 自动更新策略与反馈表单
    check("update040.first", UpdatePolicy.shouldAutoCheck(null, 1_000L))
    check("update040.throttle", !UpdatePolicy.shouldAutoCheck(1_000L, 1_000L + UpdatePolicy.AUTO_CHECK_INTERVAL_MS - 1))
    check("update040.due", UpdatePolicy.shouldAutoCheck(1_000L, 1_000L + UpdatePolicy.AUTO_CHECK_INTERVAL_MS))
    check("update040.clockback", UpdatePolicy.shouldAutoCheck(2_000L, 1_000L))
    check("update040.notify.new", UpdatePolicy.shouldNotify("0.5.0", "0.4.0", null))
    check("update040.notify.dedupe", !UpdatePolicy.shouldNotify("0.5.0", "0.4.0", "v0.5.0"))
    check("update040.notify.old", !UpdatePolicy.shouldNotify("0.4.0", "0.4.0", null))
    eq("feedback.url.addhttps", "https://example.com", Feedback.normalizeNodeUrl("example.com/"))
    eq("feedback.url.rejectHttp", null, Feedback.normalizeNodeUrl("http://example.com"))
    eq("feedback.url.rejectAuth", null, Feedback.normalizeNodeUrl("https://user:pass@example.com"))
    eq("feedback.url.rejectQuery", null, Feedback.normalizeNodeUrl("https://example.com/?a=1"))
    val bugDraft = FeedbackDraft(
        kind = Feedback.KIND_BUG, title = "下载中断", content = "切换 Wi-Fi 后任务没有继续",
        appVersion = "0.4.0", appVersionCode = 6, androidApi = 34, abis = "arm64-v8a",
    )
    eq("feedback.bug.valid", null, Feedback.validate(bugDraft))
    eq("feedback.bug.title", "[反馈] 下载中断", Feedback.effectiveTitle(bugDraft))
    val nodeDraft = FeedbackDraft(
        kind = Feedback.KIND_NODE, title = "", content = "支持 release 和 raw", nodeUrl = "cdn.example.com",
        appVersion = "0.4.0",
    )
    eq("feedback.node.valid", null, Feedback.validate(nodeDraft))
    eq("feedback.node.title", "[新节点] https://cdn.example.com", Feedback.effectiveTitle(nodeDraft))
    eq("feedback.node.payloadUrl", "https://cdn.example.com", Feedback.toPayload(nodeDraft).nodeUrl)
    eq("feedback.node.payloadBody", nodeDraft.content, Feedback.toPayload(nodeDraft).body)
    check("feedback.node.body", Feedback.buildBody(nodeDraft).contains("https://cdn.example.com"))
    val bugPayload = Feedback.toPayload(bugDraft)
    eq("feedback.bug.payloadBody", bugDraft.content, bugPayload.body)
    check(
        "feedback.bug.payloadNoWrap",
        !bugPayload.body.contains("### 类型") && !bugPayload.body.contains("### 客户端信息"),
        bugPayload.body,
    )
    eq("feedback.bug.payloadRequestId", "req-fixed", Feedback.payloadFor(bugDraft, "req-fixed").requestId)
    eq("feedback.short", "正文至少写 5 个字，方便定位问题", Feedback.validate(bugDraft.copy(content = "卡")))
    eq("feedback.badkind", "请选择反馈类型", Feedback.validate(bugDraft.copy(kind = "other")))
    eq("feedback.config.base", "https://mirrorhub-feedback.netlify.app/v1/config/feedback.json", Feedback.CONFIG_URL)
    val cfg = Feedback.parseConfig("""{"relay_urls":["https://relay.example.com/","https://relay.example.com","http://bad.example.com"]}""")
    eq("feedback.config.parse", listOf("https://relay.example.com/v1/feedback"), cfg?.relayUrls)
    eq("feedback.config.full", "https://relay.example.com/v1/feedback", Feedback.endpointFor("https://relay.example.com/v1/feedback/"))
    eq("feedback.config.bad", null, Feedback.parseConfig("""{"error":"nope"}"""))

    // 发布前补漏：更新摘要策略、预发布/多资产过滤、配置来源固定、中继错误映射与 HTTP 交互
    val digestEl = Json.parseToJsonElement(
        """{"draft":false,"prerelease":false,"tag_name":"v0.5.0","assets":[{"name":"mirrorhub-0.4.0.apk","size":10,"browser_download_url":"https://x/old.apk"},{"name":"mirrorhub-0.5.0.apk","size":20,"browser_download_url":"https://x/new.apk","digest":"sha256:${"a".repeat(64)}"}]}"""
    )
    val digestUpd = GitHubApi.parseAppUpdate(digestEl)
    check(
        "update040.asset.exact",
        digestUpd != null && digestUpd.assetName == "mirrorhub-0.5.0.apk" && UpdatePolicy.canAutoInstall(digestUpd),
        digestUpd.toString(),
    )
    val noDigestEl = Json.parseToJsonElement(
        """{"draft":false,"prerelease":false,"tag_name":"v0.5.0","assets":[{"name":"mirrorhub-0.5.0.apk","size":20,"browser_download_url":"https://x/new.apk"}]}"""
    )
    val noDigestUpd = GitHubApi.parseAppUpdate(noDigestEl)
    check("update040.nodigest", noDigestUpd != null && noDigestUpd.digest == null && !UpdatePolicy.canAutoInstall(noDigestUpd), noDigestUpd.toString())
    val badDigestUpd = GitHubApi.parseAppUpdate(
        Json.parseToJsonElement(
            """{"draft":false,"tag_name":"v0.5.0","assets":[{"name":"mirrorhub-0.5.0.apk","size":20,"browser_download_url":"https://x/new.apk","digest":"md5:abcd"}]}"""
        )
    )
    check("update040.baddigest", badDigestUpd != null && !UpdatePolicy.canAutoInstall(badDigestUpd), badDigestUpd.toString())
    eq(
        "update040.prerelease",
        null,
        GitHubApi.parseAppUpdate(Json.parseToJsonElement(
            """{"draft":false,"prerelease":true,"tag_name":"v0.5.0","assets":[{"name":"mirrorhub-0.5.0.apk","size":20,"browser_download_url":"https://x/new.apk","digest":"sha256:${"a".repeat(64)}"}]}"""
        )),
    )
    eq(
        "update040.wrongasset",
        null,
        GitHubApi.parseAppUpdate(Json.parseToJsonElement(
            """{"draft":false,"tag_name":"v0.5.0","assets":[{"name":"mirrorhub-0.4.0.apk","size":10,"browser_download_url":"https://x/old.apk"}]}"""
        )),
    )

    val configSources = Feedback.configSources(123L)
    eq("feedback.configurls.count", 1, configSources.size)
    eq("feedback.configurls.first", "${Feedback.CONFIG_URL}?x=123", configSources.first().configUrl)
    eq("feedback.configurls.sigfirst", "${Feedback.CONFIG_SIG_URL}?x=123", configSources.first().sigUrl)
    val feedbackSig = "sVUU4E5vTVGiWFacVIQEZ94OgBv9XaVEDXeh7l8tMbambd4V0ED3khsDcwAxfCQTrzHSgxLY+NvlxC016bFwBA=="
    check("feedback.config.sig.valid", Feedback.verifyConfigSignature("mirrorhub-ed25519-test-vector", feedbackSig))
    check("feedback.config.sig.tampered", !Feedback.verifyConfigSignature("mirrorhub-ed25519-test-vector!", feedbackSig))
    check("feedback.config.sig.missing", !Feedback.verifyConfigSignature("mirrorhub-ed25519-test-vector", null) && !Feedback.verifyConfigSignature("mirrorhub-ed25519-test-vector", ""))
    eq("feedback.err.invalid", "请填写有效的 https 节点地址", Feedback.failureMessage(400, "invalid_node_url"))
    eq("feedback.err.rate", "提交过于频繁，请稍后再试", Feedback.failureMessage(429, "upstream_rate_limited"))
    eq("feedback.err.rate_limited", "提交过于频繁，请稍后再试", Feedback.failureMessage(429, "rate_limited"))
    eq("feedback.err.config", "提交通道尚未配置，可复制内容或改用系统分享", Feedback.failureMessage(503, "relay_not_configured"))
    eq("feedback.err.english", "提交内容未通过校验", Feedback.failureMessage(400, "unknown_english_error"))

    val relayServer = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
    val relayPool = java.util.concurrent.Executors.newCachedThreadPool()
    relayServer.executor = relayPool
    val seenBody = java.util.concurrent.atomic.AtomicReference("")
    fun reply(ex: com.sun.net.httpserver.HttpExchange, code: Int, body: String, headers: Map<String, String> = emptyMap()) {
        headers.forEach { (k, v) -> ex.responseHeaders.add(k, v) }
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) }
        ex.close()
    }
    relayServer.createContext("/ok") { ex ->
        seenBody.set(ex.requestBody.readBytes().toString(Charsets.UTF_8))
        reply(ex, 200, """{"ok":true,"issue_url":"https://github.com/example/ignored/issues/7"}""")
    }
    relayServer.createContext("/bad") { ex -> reply(ex, 400, """{"ok":false,"error":"invalid_node_url"}""") }
    relayServer.createContext("/rate") { ex -> reply(ex, 429, """{"ok":false,"error":"upstream_rate_limited"}""") }
    relayServer.createContext("/redirect") { ex ->
        reply(ex, 302, "", mapOf("Location" to "https://evil.example.com/"))
    }
    relayServer.start()
    try {
        val sessionUrl = "http://127.0.0.1:${relayServer.address.port}"
        val payload = Feedback.toPayload(bugDraft).copy(requestId = "req-test")
        val okRes = Feedback.postFeedback("$sessionUrl/ok", payload, connectTimeoutMs = 2000, readTimeoutMs = 3000)
        check("feedback.submit.ok", okRes.ok && okRes.error == null, okRes.toString())
        check("feedback.submit.body", seenBody.get().contains("\"request_id\":\"req-test\""), seenBody.get())
        check("feedback.submit.rawbody", seenBody.get().contains("\"body\":\"切换 Wi-Fi 后任务没有继续\""), seenBody.get())
        eq("feedback.submit.bad", "请填写有效的 https 节点地址", Feedback.postFeedback("$sessionUrl/bad", payload, 2000, 3000).error)
        eq("feedback.submit.rate", "提交过于频繁，请稍后再试", Feedback.postFeedback("$sessionUrl/rate", payload, 2000, 3000).error)
        eq("feedback.submit.redirect", "反馈提交失败（HTTP 302）", Feedback.postFeedback("$sessionUrl/redirect", payload, 2000, 3000).error)
    } finally {
        relayServer.stop(0)
        relayPool.shutdownNow()
    }

    runMarkdownTests()
    runApkInspectorTests()
    runAppUpdatePolicyTests()
    runAppUpdateFixtureTests()
    runRepoAccessPolicyTests()
    runDirectTests()
    runStoreCollectionTests()
    runGitHubOAuthTests()

    println("$passed passed, $failed failed")
    if (failed > 0) exitProcess(1)
}
