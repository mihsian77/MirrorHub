package com.mirrorhub.android

internal fun runRepoAccessPolicyTests() {
    eq("policy.owner.default", true, RepoAccessPolicy.isBlockedOwner("mihsian77"))
    eq("policy.owner.case", true, RepoAccessPolicy.isBlockedOwner(" Mihsian77/ "))
    eq("policy.owner.other", false, RepoAccessPolicy.isBlockedOwner("octocat"))

    eq("policy.repo.block", true, RepoAccessPolicy.isBlocked("mihsian77", "PrivateTool"))
    eq("policy.repo.allow", false, RepoAccessPolicy.isBlocked("mihsian77", "MirrorHub"))
    eq("policy.repo.allow.case", false, RepoAccessPolicy.isBlocked("MIHSIAN77", "mirrorhub"))
    eq("policy.repo.allow.git", false, RepoAccessPolicy.isBlockedFullName("mihsian77/MirrorHub.git"))
    eq("policy.full.block", true, RepoAccessPolicy.isBlockedFullName(" mihsian77/Other "))
    eq("policy.full.other.owner", false, RepoAccessPolicy.isBlockedFullName("octocat/Hello-World"))
    eq("policy.full.no.repo", false, RepoAccessPolicy.isBlockedFullName("mihsian77"))

    val items = listOf(
        GitHubApi.RepoItem("mihsian77/PrivateTool", null, null, null),
        GitHubApi.RepoItem("mihsian77/MirrorHub", null, null, null),
        GitHubApi.RepoItem("octocat/Hello-World", null, null, null),
    )
    eq(
        "policy.filter",
        listOf("mihsian77/MirrorHub", "octocat/Hello-World"),
        RepoAccessPolicy.filterAllowed(items) { it.fullName }.map { it.fullName },
    )

    eq(
        "policy.target.release.block",
        true,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://github.com/mihsian77/PrivateTool/releases/download/v1/app.apk")),
    )
    eq(
        "policy.target.release.allow",
        false,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://github.com/mihsian77/MirrorHub/releases/download/v0.5.0-pre/mirrorhub-v0.5.0-pre.apk")),
    )
    eq(
        "policy.target.raw.block",
        true,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://raw.githubusercontent.com/mihsian77/PrivateTool/main/README.md")),
    )
    eq(
        "policy.target.codeload.block",
        true,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://codeload.github.com/mihsian77/PrivateTool/zip/refs/heads/main")),
    )
    eq(
        "policy.target.repo.block",
        true,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://github.com/mihsian77/PrivateTool")),
    )
    eq(
        "policy.target.author.allowed",
        false,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://github.com/mihsian77")),
    )
    eq(
        "policy.target.other",
        false,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://github.com/octocat/Hello-World/releases/download/v1/app.apk")),
    )
    eq(
        "policy.target.direct",
        false,
        RepoAccessPolicy.isBlockedTarget(GitHubUrl.parse("https://example.com/mihsian77/PrivateTool/app.apk")),
    )

    eq("policy.full.double.slash", true, RepoAccessPolicy.isBlockedFullName("mihsian77//PrivateTool/"))

    eq(
        "policy.url.query.fragment",
        true,
        RepoAccessPolicy.isBlockedUrl("https://github.com/mihsian77/PrivateTool/releases/download/v1/app.apk?x=1#top"),
    )
    eq(
        "policy.url.dotgit.slash",
        true,
        RepoAccessPolicy.isBlockedUrl("https://github.com/mihsian77/PrivateTool.git/"),
    )
    eq(
        "policy.url.case.host",
        true,
        RepoAccessPolicy.isBlockedUrl("https://GitHub.com/MIHSIAN77/PrivateTool"),
    )
    eq(
        "policy.url.double.slash",
        true,
        RepoAccessPolicy.isBlockedUrl("https://github.com//mihsian77//PrivateTool//"),
    )
    eq(
        "policy.url.encoded.owner",
        true,
        RepoAccessPolicy.isBlockedUrl("https://github.com/mihsian%37%37/PrivateTool"),
    )
    eq(
        "policy.url.encoded.slash",
        true,
        RepoAccessPolicy.isBlockedUrl("https://github.com/mihsian77%2FPrivateTool"),
    )
    eq(
        "policy.url.allowed.query",
        false,
        RepoAccessPolicy.isBlockedUrl("https://github.com/mihsian77/MirrorHub/releases/tag/v0.5.0-pre?x=1#top"),
    )
    eq(
        "policy.url.other.same.repo",
        false,
        RepoAccessPolicy.isBlockedUrl("https://github.com/octocat/MirrorHub"),
    )

    val blockedRepo = GitHubApi.RepoItem("mihsian77/PrivateTool", null, null, null)
    val allowedRepo = GitHubApi.RepoItem("mihsian77/MirrorHub", null, null, null)
    val scanned = GitHubApi.scanAllowedPages(
        1,
        maxPages = 5,
        load = { p ->
            when (p) {
                1 -> GitHubApi.Paged(listOf(blockedRepo), true, page = 1)
                2 -> GitHubApi.Paged(listOf(allowedRepo), true, page = 2)
                else -> null
            }
        },
        allowed = { RepoAccessPolicy.isAllowedFullName(it.fullName) },
    )
    eq("policy.search.scan.page", 2, scanned?.page)
    eq("policy.search.scan.items", listOf("mihsian77/MirrorHub"), scanned?.items?.map { it.fullName })
    val exhausted = GitHubApi.scanAllowedPages(
        1,
        maxPages = 5,
        load = { p ->
            if (p == 1) GitHubApi.Paged(listOf(blockedRepo), true, page = 1)
            else GitHubApi.Paged(emptyList(), false, page = 2)
        },
        allowed = { RepoAccessPolicy.isAllowedFullName(it.fullName) },
    )
    eq("policy.search.scan.exhausted", false, exhausted?.truncated)
    val failedAfterFilter = GitHubApi.scanAllowedPages(
        1,
        maxPages = 5,
        load = { p ->
            if (p == 1) GitHubApi.Paged(listOf(blockedRepo), true, page = 1)
            else null
        },
        allowed = { RepoAccessPolicy.isAllowedFullName(it.fullName) },
    )
    eq("policy.search.scan.failed.after.filter", null, failedAfterFilter)
    val firstPageFailed = GitHubApi.scanAllowedPages<GitHubApi.RepoItem>(
        1,
        maxPages = 5,
        load = { null },
        allowed = { RepoAccessPolicy.isAllowedFullName(it.fullName) },
    )
    eq("policy.search.scan.failed.first", null, firstPageFailed)

    val authorBatch = GitHubApi.collectAllowedPageBatch(
        1,
        maxPages = 1,
        perPage = 1,
        load = { p ->
            when (p) {
                1 -> listOf(blockedRepo)
                2 -> listOf(allowedRepo)
                else -> emptyList()
            }
        },
        allowed = { RepoAccessPolicy.isAllowedFullName(it.fullName) },
    )
    eq("policy.author.scan.page", 3, authorBatch.nextPage)
    eq("policy.author.scan.items", listOf("mihsian77/MirrorHub"), authorBatch.items.map { it.fullName })
}
