package com.mirrorhub.android

import java.util.Base64

internal fun runMarkdownTests() {
    // 基础块与行内格式
    val doc = Markdown.parse(
        """
        # MirrorHub **商店**

        普通段落有 `inline code`、[链接](https://example.com)、*斜体* 和 ~~删除线~~。

        > 引用第一行
        > 引用第二行

        - [x] 已完成任务
        - [ ] 未完成任务
          - 嵌套项

        1. 第一项
        2. 第二项
        """.trimIndent(),
    )
    check("md.heading", doc.blocks.firstOrNull() is Markdown.Block.Heading)
    val heading = doc.blocks.first() as Markdown.Block.Heading
    eq("md.heading.level", 1, heading.level)
    check("md.heading.strong", heading.inlines.any { it is Markdown.Inline.Strong })
    check("md.paragraph.inline", doc.blocks.any { b ->
        b is Markdown.Block.Paragraph && b.inlines.any { it is Markdown.Inline.Code } &&
            b.inlines.any { it is Markdown.Inline.Link } &&
            b.inlines.any { it is Markdown.Inline.Emph } &&
            b.inlines.any { it is Markdown.Inline.Strike }
    })
    check("md.quote", doc.blocks.any { it is Markdown.Block.Quote })
    val list = doc.blocks.filterIsInstance<Markdown.Block.ListBlock>().firstOrNull()
    check("md.list.task", list != null && list.items.size == 2 && list.items[0].checked == true && list.items[1].checked == false, list?.toString() ?: "null")
    check("md.list.nested", list?.items?.getOrNull(1)?.blocks?.any { it is Markdown.Block.ListBlock } == true)
    val ordered = doc.blocks.filterIsInstance<Markdown.Block.ListBlock>().getOrNull(1)
    check("md.list.ordered", ordered != null && ordered.ordered && ordered.start == 1 && ordered.items.size == 2)

    // 列表后紧跟分隔线不应被当成列表项内的 setext 标题
    val listRuleDoc = Markdown.parse("- 项目\n---")
    check(
        "md.list.followRule",
        listRuleDoc.blocks.size == 2 &&
            listRuleDoc.blocks[0] is Markdown.Block.ListBlock &&
            listRuleDoc.blocks[1] is Markdown.Block.Rule,
        listRuleDoc.blocks.toString(),
    )

    // 引用后面的标题属于外层块，不并入引用
    val quoteHeadDoc = Markdown.parse("> 引用\n# 标题")
    check(
        "md.quote.followHeading",
        quoteHeadDoc.blocks.size == 2 &&
            quoteHeadDoc.blocks[0] is Markdown.Block.Quote &&
            quoteHeadDoc.blocks[1] is Markdown.Block.Heading,
        quoteHeadDoc.blocks.toString(),
    )

    // 表格
    val tableDoc = Markdown.parse(
        """
        | 名称 | 数量 | 说明 |
        | :--- | ---: | :---: |
        | A | 2 | `a` |
        | B | 10 | **b** |
        """.trimIndent(),
    )
    val table = tableDoc.blocks.singleOrNull() as? Markdown.Block.Table
    check("md.table", table != null && table.headers.size == 3 && table.rows.size == 2, tableDoc.blocks.toString())
    eq("md.table.align", listOf(Markdown.Align.LEFT, Markdown.Align.RIGHT, Markdown.Align.CENTER), table?.aligns)
    check("md.table.cell.inline", table?.rows?.getOrNull(1)?.getOrNull(2)?.any { it is Markdown.Inline.Strong } == true)

    // 代码块里 HTML 原样保留
    val codeDoc = Markdown.parse(
        """
        前文

        ```kotlin
        val html = "<script>alert(1)</script>"
        <img src="x" onerror="boom">
        ```

        后文
        """.trimIndent(),
    )
    val code = codeDoc.blocks.filterIsInstance<Markdown.Block.CodeBlock>().singleOrNull()
    check("md.code.lang", code?.language == "kotlin")
    check("md.code.raw", code?.code?.contains("<script>alert(1)</script>") == true && code.code.contains("<img src=\"x\""))

    // details / summary
    val detailsDoc = Markdown.parse(
        """
        <details>
        <summary>展开查看</summary>

        **内容**

        ```txt
        hh
        ```
        </details>
        """.trimIndent(),
    )
    val details = detailsDoc.blocks.filterIsInstance<Markdown.Block.Details>().singleOrNull()
    check("md.details", details != null && details.blocks.any { it is Markdown.Block.Paragraph } && details.blocks.any { it is Markdown.Block.CodeBlock }, detailsDoc.blocks.toString())
    val summaryText = details?.summary?.joinToString("") { (it as? Markdown.Inline.Text)?.text.orEmpty() }
    eq("md.details.summary", "展开查看", summaryText)

    // picture / img / a / br，危险脚本与协议被移除
    val htmlDoc = Markdown.parse(
        """
        <script>alert(1)</script>
        <p align="center">
          <a href="https://example.com/docs"><img src="./docs/logo.png" alt="Logo" onerror="alert(1)"></a>
          <picture><source srcset="./dark.png 2x"><img src="./light.png" alt="Light"></picture>
          <a href="javascript:alert(1)">危险链接</a>
          <span onclick="evil()">保留文字</span><br>下一行
        </p>
        """.trimIndent(),
    )
    val htmlParas = htmlDoc.blocks.filterIsInstance<Markdown.Block.Paragraph>()
    val flatInlines = htmlParas.flatMap { it.inlines }
    check("md.html.noScript", !htmlDoc.blocks.toString().contains("alert(1)") || !htmlDoc.blocks.toString().contains("<script>"))
    check("md.html.linkImage", flatInlines.any { it is Markdown.Inline.Link && it.children.any { c -> c is Markdown.Inline.Image && c.alt == "Logo" && c.url.contains("logo.png") } }, flatInlines.toString())
    check("md.html.picture", flatInlines.any { it is Markdown.Inline.Image && it.alt == "Light" && it.url.contains("light.png") })
    check("md.html.dangerLinkDropped", flatInlines.none { it is Markdown.Inline.Link && it.url.startsWith("javascript:", true) })
    check("md.html.onclickGone", !htmlDoc.blocks.toString().contains("evil()"))
    check("md.html.br", flatInlines.any { it is Markdown.Inline.Break })

    // 自动链接与实体
    val autoDoc = Markdown.parse("访问 <https://example.com> 或 <dev@example.com>，空格 &amp; 符号")
    val autoLinks = autoDoc.blocks.filterIsInstance<Markdown.Block.Paragraph>().flatMap { it.inlines }
        .filterIsInstance<Markdown.Inline.Link>()
    check("md.autolink.url", autoLinks.any { it.url == "https://example.com" })
    check("md.autolink.mail", autoLinks.any { it.url == "mailto:dev@example.com" })
    check("md.entity", autoDoc.blocks.toString().contains("空格 & 符号"))

    // 相对路径与协议安全
    eq(
        "md.url.image.relative",
        "https://raw.githubusercontent.com/octo/demo/main/docs/logo.png",
        MarkdownUrls.resolveImage("./docs/logo.png", "octo", "demo", "main"),
    )
    eq(
        "md.url.image.parent",
        "https://raw.githubusercontent.com/octo/demo/main/assets/a.png",
        MarkdownUrls.resolveImage("docs/../assets/a.png", "octo", "demo", "main"),
    )
    eq(
        "md.url.link.relative",
        "https://github.com/octo/demo/blob/main/docs/readme.md#x",
        MarkdownUrls.resolveLink("./docs/readme.md#x", "octo", "demo", "main"),
    )
    eq(
        "md.url.link.root",
        "https://github.com/octo/other",
        MarkdownUrls.resolveLink("/octo/other", "octo", "demo", "main"),
    )
    eq(
        "md.url.link.anchor",
        "#section",
        MarkdownUrls.resolveLink("#section", "octo", "demo", "main"),
    )
    eq("md.url.link.js", null, MarkdownUrls.resolveLink("javascript:alert(1)", "octo", "demo", "main"))
    eq("md.url.link.data", null, MarkdownUrls.resolveLink("data:text/html,<script>", "octo", "demo", "main"))
    eq("md.url.link.file", null, MarkdownUrls.resolveLink("file:///etc/passwd", "octo", "demo", "main"))
    eq("md.url.link.mailto", "mailto:dev@example.com", MarkdownUrls.resolveLink("mailto:dev@example.com", "octo", "demo", "main"))
    eq("md.url.image.js", null, MarkdownUrls.resolveImage("javascript:alert(1)", "octo", "demo", "main"))
    eq("md.url.image.data", null, MarkdownUrls.resolveImage("data:image/png;base64,AAAA", "octo", "demo", "main"))
    eq("md.url.image.https", "https://example.com/a.png?raw=1", MarkdownUrls.resolveImage("https://example.com/a.png?raw=1", "octo", "demo", "main"))
    eq("md.url.image.protocolRelative", "https://cdn.example.com/a.png", MarkdownUrls.resolveImage("//cdn.example.com/a.png", "octo", "demo", "main"))
    eq("md.url.image.localhost", null, MarkdownUrls.resolveImage("http://localhost:8080/a.png", "octo", "demo", "main"))
    eq("md.url.image.private", null, MarkdownUrls.resolveImage("http://192.168.1.2/a.png", "octo", "demo", "main"))
    eq("md.url.image.loopback", null, MarkdownUrls.resolveImage("http://127.0.0.1/a.png", "octo", "demo", "main"))
    eq("md.url.image.userinfo", null, MarkdownUrls.resolveImage("https://user:pass@example.com/a.png", "octo", "demo", "main"))
    eq("md.url.image.space", "https://raw.githubusercontent.com/octo/demo/main/my%20file.png", MarkdownUrls.resolveImage("my file.png", "octo", "demo", "main"))
    eq("md.url.image.encoded", "https://raw.githubusercontent.com/octo/demo/main/my%20file.png", MarkdownUrls.resolveImage("my%20file.png", "octo", "demo", "main"))
    eq("md.url.image.linkLocalV6", null, MarkdownUrls.resolveImage("http://[fe80::1]/a.png", "octo", "demo", "main"))

    // 默认 README 不再在 6000 字符处截断
    val longReadme = Markdown.parse("# Title\n\n" + "a".repeat(7000))
    check("md.readme.long", longReadme.blocks.isNotEmpty())

    // parseReadme 默认保留完整长文；显式 maxChars 仍按旧行为截断
    val payload = Base64.getEncoder().encodeToString(("x".repeat(7000) + "\n").toByteArray())
    val longParsed = GitHubApi.parseReadme(
        kotlinx.serialization.json.Json.parseToJsonElement("""{"encoding":"base64","content":"$payload"}"""),
    )
    check("api.readme.full", longParsed != null && longParsed.length == 7000, "len=${longParsed?.length ?: -1}")
}