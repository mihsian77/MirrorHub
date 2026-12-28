package com.mirrorhub.android

/** 商店首页主题与本地合集 JSON 编解码回归。 */
internal fun runStoreCollectionTests() {
    // 主题与种子：4 个主题、12 个种子，仓库名可解析且不重复
    eq("store.themes.count", 4, StoreCatalog.themes.size)
    eq("store.seeds.count", 12, StoreCatalog.allSeeds.size)
    eq("store.seeds.unique", 12, StoreCatalog.allSeeds.map { it.repo.lowercase() }.distinct().size)
    check("store.seeds.parse", StoreCatalog.allSeeds.all { CollectionCodec.parseRepo(it.repo) == it.repo })
    eq("store.theme.transfer.seeds", 3, StoreCatalog.theme("transfer")?.seeds?.size)
    eq("store.theme.missing", null, StoreCatalog.theme("nope"))
    check("store.theme.queries.qualified", StoreCatalog.themes.all { StoreCatalog.isRepoOnlyQuery(it.query) })
    check("store.query.normal", !StoreCatalog.isRepoOnlyQuery("mirrorhub"))
    check("store.query.owner.repo", !StoreCatalog.isRepoOnlyQuery("localsend/localsend"))
    check("store.query.topic.space", StoreCatalog.isRepoOnlyQuery("android topic:file-transfer"))

    // 仓库地址归一：owner/repo、GitHub 链接、带 .git 与后续路径；拒绝作者页、其他平台和非法输入
    eq("collection.repo.plain", "localsend/localsend", CollectionCodec.parseRepo("localsend/localsend"))
    eq("collection.repo.trim", "Owner/Repo", CollectionCodec.parseRepo("  Owner/Repo  "))
    eq("collection.repo.git", "Owner/Repo", CollectionCodec.parseRepo("Owner/Repo.git"))
    eq(
        "collection.repo.url",
        "localsend/localsend",
        CollectionCodec.parseRepo("https://github.com/localsend/localsend/releases/tag/v1.0"),
    )
    eq("collection.repo.author", null, CollectionCodec.parseRepo("localsend"))
    eq("collection.repo.otherhost", null, CollectionCodec.parseRepo("https://gitlab.com/a/b"))
    eq("collection.repo.extra", null, CollectionCodec.parseRepo("a/b/c"))
    eq("collection.repo.dotdot", null, CollectionCodec.parseRepo("a/.."))
    eq("collection.repo.badowner", null, CollectionCodec.parseRepo("-a/b"))
    eq("collection.repo.space", null, CollectionCodec.parseRepo("a/b c"))

    // 往返一致：多合集、空合集、顺序保留
    val original = listOf(
        LocalCollection(
            id = "c-transfer",
            name = "本地传输",
            apps = listOf("localsend/localsend", "KDE/kdeconnect-android", "slowscript/warpinator-android"),
        ),
        LocalCollection(id = "c-empty", name = "待整理", apps = emptyList()),
    )
    val encoded = CollectionCodec.encode(original)
    check("collection.encode.schema", encoded.contains("\"schema\""), encoded)
    check("collection.encode.pretty", encoded.contains("\n"), encoded)
    val decoded = CollectionCodec.decode(encoded)
    check("collection.roundtrip.ok", decoded.ok, decoded.error.orEmpty())
    eq("collection.roundtrip.list", original, decoded.collections)
    eq("collection.empty.roundtrip", emptyList<LocalCollection>(), CollectionCodec.decode(CollectionCodec.encode(emptyList())).collections)

    // 导入容错：缺 id 自动生成，应用去重并忽略大小写，缺 schema 可导入
    val loose = CollectionCodec.decode(
        """
        {"collections":[
          {"name":"工具","apps":["localsend/localsend","LocalSend/LocalSend","https://github.com/termux/termux-app"]}
        ]}
        """.trimIndent()
    )
    check("collection.loose.ok", loose.ok, loose.error.orEmpty())
    eq("collection.loose.id", "c1-import", loose.collections.firstOrNull()?.id)
    eq(
        "collection.loose.apps",
        listOf("localsend/localsend", "termux/termux-app"),
        loose.collections.firstOrNull()?.apps,
    )

    // 校验失败：解析错误、版本、结构、名称、id、仓库
    check("collection.err.blank", !CollectionCodec.decode("  ").ok)
    check("collection.err.json", !CollectionCodec.decode("{").ok)
    check("collection.err.array", !CollectionCodec.decode("[]").ok)
    check("collection.err.version", !CollectionCodec.decode("""{"schema":2,"collections":[]}""").ok)
    check("collection.err.missing", !CollectionCodec.decode("""{"schema":1}""").ok)
    check("collection.err.item", !CollectionCodec.decode("""{"collections":[1]}""").ok)
    check("collection.err.name", !CollectionCodec.decode("""{"collections":[{"name":"  ","apps":[]}]}""").ok)
    check("collection.err.name.long", !CollectionCodec.decode("""{"collections":[{"name":"${"a".repeat(41)}","apps":[]}]}""").ok)
    check("collection.err.name.dup", !CollectionCodec.decode("""{"collections":[{"name":"A","apps":[]},{"name":"a","apps":[]}]}""").ok)
    check("collection.err.id", !CollectionCodec.decode("""{"collections":[{"id":"a b","name":"A","apps":[]}]}""").ok)
    check("collection.err.id.dup", !CollectionCodec.decode("""{"collections":[{"id":"x","name":"A","apps":[]},{"id":"x","name":"B","apps":[]}]}""").ok)
    check("collection.err.apps.missing", !CollectionCodec.decode("""{"collections":[{"name":"A"}]}""").ok)
    check("collection.err.apps.type", !CollectionCodec.decode("""{"collections":[{"name":"A","apps":[1]}]}""").ok)
    check("collection.err.repo", !CollectionCodec.decode("""{"collections":[{"name":"A","apps":["not-a-repo"]}]}""").ok)
    check("collection.err.too.many", !CollectionCodec.decode("""{"collections":[${(1..51).joinToString(",") { """{"name":"C$it","apps":[]}""" }}]}""").ok)
    check("collection.err.too.many.apps", !CollectionCodec.decode("""{"collections":[{"name":"A","apps":[${(1..101).joinToString(",") { "\"o/r$it\"" }}]}]}""").ok)
    check("collection.err.too.long", !CollectionCodec.decode("x".repeat(CollectionCodec.MAX_JSON_CHARS + 1)).ok)
}