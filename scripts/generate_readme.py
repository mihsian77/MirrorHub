#!/usr/bin/env python3
"""动态生成 README.md
从 nodes.json / status.json / graveyard.json 读取最新数据，生成包含实时节点排行的 README
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from jsonio import load_json
from layout import data_path
from allowlist import load_allowed_apex, load_blocked_domains, is_allowed_node, is_blocked_node

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = data_path("nodes.json")
STATUS_FILE = data_path("status.json")
GRAVEYARD_FILE = data_path("graveyard.json")
README_FILE = os.path.join(HERE, "..", "README.md")



def main():
    config = load_json(NODES_FILE, {"categories": {}, "total_nodes": 0})
    status = load_json(STATUS_FILE, {"nodes": {}, "summary": {}, "checked_at": "未知"})
    graveyard = load_json(GRAVEYARD_FILE, {"nodes": []})

    blocked_domains = load_blocked_domains()
    allowed_apex = load_allowed_apex()

    # 展平节点：黑名单 opt-out、白名单域名外的节点不进入公开榜单/统计，
    # 与 mirrors.json / active-nodes.json / 签名清单保持同一口径
    all_nodes = {}
    for cat_name, cat in config["categories"].items():
        for n in cat["nodes"]:
            if is_blocked_node(n, blocked_domains):
                continue
            if allowed_apex and not is_allowed_node(n, allowed_apex):
                continue
            all_nodes[n["id"]] = (cat_name, n)

    # 在线且通过内容校验的节点按延迟排序；按域名去重，与 mirrors.json 对齐
    online = []
    seen_domains = set()
    for nid, e in status["nodes"].items():
        if e["status"] != "online" or not e.get("verified") or nid not in all_nodes:
            continue
        cat, n = all_nodes[nid]
        domain = n["url"].replace("https://", "").replace("http://", "").rstrip("/")
        if domain in seen_domains:
            continue
        seen_domains.add(domain)
        lat = e.get("avg_latency_ms") or e.get("latency_ms") or 99999
        online.append((lat, n["name"], n["url"], cat, e.get("bandwidth_mbps"), e.get("range_ok")))
    # 服务端分段校验通过的排前面；伪 Range 沉后但仍展示，方便判断是否只适合单流
    online.sort(key=lambda x: (0 if x[5] is True else (2 if x[5] is False else 1), x[0]))

    # 不稳定节点（同样只看公开白名单候选）
    unstable = []
    for nid, e in status["nodes"].items():
        if e["status"] == "unstable" and nid in all_nodes:
            cat, n = all_nodes[nid]
            unstable.append((nid, n["name"], e.get("consecutive_failures", 0)))

    # 分类统计（与公开榜单同口径）
    cat_counts = {
        cat: sum(1 for n in data["nodes"]
                 if not is_blocked_node(n, blocked_domains)
                 and (not allowed_apex or is_allowed_node(n, allowed_apex)))
        for cat, data in config["categories"].items()
    }
    public_total = sum(cat_counts.values())
    cat_labels = {
        "universal_proxy": "通用代理",
        "web_mirror": "网页镜像",
        "clone_specialized": "Clone 专用",
        "cdn_raw": "CDN Raw"
    }

    summary = status.get("summary", {})
    checked_at = status.get("checked_at", "未知")

    # 生成在线节点表格
    online_table = ""
    for i, (lat, name, url, cat, bw, range_ok) in enumerate(online, 1):
        label = cat_labels.get(cat, cat)
        bw_txt = f"{bw} MB/s" if bw else "-"
        range_txt = "支持" if range_ok is True else ("异常" if range_ok is False else "未测")
        online_table += f"| {i} | {lat}ms | {name} | {bw_txt} | {range_txt} | `{url}` | {label} |\n"

    # 生成不稳定节点表格：只列失败次数最多的前 20，全量放 status.json，README 不至于被长表淹没
    unstable_section = ""
    SHOW_UNSTABLE = 20
    if unstable:
        unstable.sort(key=lambda x: -x[2])
        head = unstable[:SHOW_UNSTABLE]
        more = len(unstable) - len(head)
        title = f"{len(unstable)} 个，列失败最多的 {len(head)} 个" if more > 0 else f"{len(unstable)} 个"
        unstable_section = f"""
### ⚠️ 不稳定节点（{title}）

最近连续失败（含内容校验未通过），暂时不进榜单；后续任一次校验通过会自动回榜。

| 节点 | 连续失败 |
|------|---------|
"""
        for nid, name, fails in head:
            unstable_section += f"| {name} (`{nid}`) | {fails} 次 |\n"
        if more > 0:
            unstable_section += f"\n其余 {more} 个从略，完整列表见 [status.json](status.json)。\n"

    # 分类统计表格
    cat_table = ""
    for cat, count in cat_counts.items():
        label = cat_labels.get(cat, cat)
        desc = {
            "universal_proxy": "通用，支持 release/archive/blob/raw/clone",
            "web_mirror": "GitHub 网页完整镜像，可直接浏览",
            "clone_specialized": "仅 git clone 加速",
            "cdn_raw": "CDN 加速，仅 raw/blob 小文件"
        }.get(cat, "")
        cat_table += f"| `{cat}` | {count} | {desc} |\n"

    readme = f"""<p align="center">
  <img src="assets/icon/icon-256.png" width="104" height="104" alt="MirrorHub">
</p>

<h1 align="center">MirrorHub</h1>

<p align="center">GitHub 加速节点池：巡检脚本自动发现、校验内容、测速，输出可以直接接入的 JSON。</p>

<p align="center">
  <a href="https://mihsian77.github.io/MirrorHub/">网页版</a> ·
  <a href="mirrors.json">mirrors.json</a> ·
  <a href="active-nodes.json">active-nodes.json</a> ·
  <a href="docs/node-format.md">接入说明</a> ·
  <a href="client/">Android 客户端</a>
</p>

> 🌐 网页版可以贴链接直接生成加速地址、看节点看板、按仓库拉近期产物：https://mihsian77.github.io/MirrorHub/

> 📊 数据自动更新于 **{checked_at}**，定时刷新。当前公开榜单 ✅ **{len(online)}** 个节点通过校验 / ⚠️ **{len(unstable)}** 不稳定 / ⚰️ **{len(graveyard['nodes'])}** 已失效归档。页面会提示数据是否已经陈旧。

## 核心特性

- **{public_total} 个白名单候选节点**，{len(cat_counts)} 大分类；只有通过内容校验的节点进入公开榜单
- **能力矩阵**：[mirrors.json](mirrors.json) 逐个标出节点支持 raw / release / clone / api 里哪几类，都是巡检实测的
- **自动发现**：从来源仓库同步 + GitHub repo search 探索，新节点自动加入待验证
- **内容校验**：每轮拉取真实 GitHub 文件并比对返回内容，只返回 HTTP 200 的落地页、软 404 一律判不合格
- **自动清理**：内容校验连续不通过的站点快速退役，网络类失败需连续失败多轮才归档
- **自动排序**：分段校验通过优先、再按平均延迟排序，接入项目直接选最快的
- **分段校验**：固定文件发 512KB Range 请求，核对 Content-Range 区间与总长，伪 Range 节点不进入快速清单
- **飞书推送**：节点状态变化时推送通知（需配置 webhook）
- **语言无关**：纯 JSON 配置，Kotlin/Python/Shell 等任意语言可接入

## 在线节点排行（分段校验通过优先）

> 仅展示白名单域名内、通过内容校验的节点；仅做网页浏览、未做内容校验的网页镜像不进入榜单。

| # | 延迟 | 名称 | 带宽 | 分段 | 地址 | 分类 |
|---|------|------|------|------|------|------|
{online_table}
{unstable_section}
## 节点分类

| 分类 | 数量 | 用途 |
|------|------|------|
{cat_table}| **合计** | **{public_total}** | |

已失效节点历史档案见 [graveyard.json](graveyard.json)（{len(graveyard['nodes'])} 个）。

## 快速接入

### 1. 拉取配置

连 GitHub raw 都打不开的环境，先拿 `bootstrap.json`（几 KB，只放最稳的几条通用代理）：
用它里面的节点拼 `fetch_path` 去拉完整清单，全挂再退回你自己打包时内置的快照。

```
冷启动用:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/bootstrap.json
随手能用:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/active-nodes.json
按能力挑:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json
全量清单:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/nodes.json
健康状态:  https://raw.githubusercontent.com/mihsian77/MirrorHub/main/status.json
```

### 2. 选节点

```
1. 拉 active-nodes.json（任意下载场景）或 mirrors.json（要区分能力）
2. 只看 verified 为真的条目；需要分段下载时要求 range_ok 为真，或至少避开 range_ok 为假的节点
3. 需要特定形态（release / raw / clone / api）先按 capabilities 过滤，镜像与直连同场竞速
4. 依次尝试，失败切换到下一个；都不优于直连时直接走直连
```

### 3. 拼接 URL

```
# 通用代理（release/archive/blob/raw）
https://gh-proxy.com/https://github.com/owner/repo/releases/download/v1.0/file.zip

# CDN Raw（仅小文件，不支持 release）
https://cdn.jsdelivr.net/gh/owner/repo@main/file.json

# Git Clone
git clone https://gitclone.com/github.com/owner/repo.git
```

`mirrors.json` 的 `contract` 是通用模板，但**不是每个节点都适用**。每个节点自带 `url_template`，
优先按它拼；只有没带 `url_template` 的节点才套 `contract` 的默认模板。几条硬规则：

- 模板自己写了 `https://`（如 jsDelivr 的 `https://{{node_url}}/gh/{{owner}}/{{repo}}@{{ref}}/{{path}}`）时，
  `{{node_url}}` 只填域名；没写协议的填完整 url（含 `https://`）
- 占位符不一样：节点模板用 `{{node_url}}` / `{{github_url}}` / `{{owner}}` / `{{repo}}` / `{{ref}}` / `{{path}}`，
  `contract` 通用模板用 `{{node}}`
- 只做 raw 的节点（cdn_raw 类）不能拿来拼 release，`capabilities` 里没有 `release` 就直接跳过

### 4. 字段说明

- `schema_version`：数据契约版本，结构有不兼容改动才升，接入方可以据此判断要不要重新适配
- `capabilities`：raw / release / clone / api 的实测结果，按需要的形态过滤，没测到的不在列表里
- `url_template` / `url_template_policy`：见上一步，决定这个节点怎么拼
- `attribution_required` / `attribution_text` / `attribution_url`：必现字段，接入方要在设置或关于页显示这段文字
- `verified_at` / `fail_reason`（status.json）：最近一次通过校验的时间，失败时记录原因

详细接入规范见 [docs/integration.md](docs/integration.md)。

## 接入示例

| 语言 | 文件 | 说明 |
|------|------|------|
| Kotlin | [examples/kotlin/MirrorHub.kt](examples/kotlin/MirrorHub.kt) | Android 项目直接复制使用 |
| Python | [examples/python/mirrorhub.py](examples/python/mirrorhub.py) | 单文件，import 即用 |
| Shell | [examples/shell/mirrorhub.sh](examples/shell/mirrorhub.sh) | source 后调用函数 |

## 接入项目

这里登记使用 MirrorHub 数据的外部项目，目前还没有登记在册的。接入方在设置或关于页
显示 `attribution_text` 即可，欢迎提 PR 补一行。

## 客户端

`client/` 下是下载客户端的核心实现（Kotlin/JVM）：读 bootstrap、按模板拼加速链接、并发测速、换节点续传下载。
Android 界面还没接，现阶段可以直接当命令行工具用，编译方式见 `client/README.md`。

## 自动维护机制

```
定时跑（GitHub Actions；schedule 在平台高峰期会延迟甚至丢弃触发，实际间隔看 status.json 的 checked_at）:
  1. 同步节点 ← 从来源仓库拉取 + Code Search 发现新域名
  2. 测速所有节点（含待验证的）← 并发测 raw+release，比对返回内容；校验通过的再补测 clone / api
  3. 更新状态:
     - 新节点测速成功 → 自动加入 nodes.json
     - 连续失败 → 标记 unstable，接入项目自动过滤
     - 内容校验连错两轮 → 直接退役进 graveyard（落地页伪装不必等网络超时）
     - 网络类连续失败多轮 → 移入 graveyard
     - 不稳定节点测速成功 → 恢复 online
  4. 自动重新生成本 README（节点排行实时更新）、active-nodes、mirrors、bootstrap
  5. 按平均延迟排序
  6. 状态变化 → 飞书推送
  7. 提交所有更新回仓库
```

节点状态流转和字段说明见 [docs/node-format.md](docs/node-format.md)。

数据文件读写位于 `data/github/`，根目录同名 JSON 是 v1 兼容副本，供旧客户端和 Pages 继续读取。目录约定见 [docs/repo-layout.md](docs/repo-layout.md)。

## 提交新节点与反馈

发现了新的 GitHub 加速节点，或者使用中遇到问题，可以在客户端里填写提交：

- 打开 MirrorHub「设置 → 反馈与提交」，选择「问题反馈」或「新节点」，首页底部也有快捷入口。
- 免登录提交通过独立中继服务把内容转成仓库 Issue，入口配置在服务端 `feedback.json`，客户端从中性服务成对拉取配置与 `feedback.sig` 并用内置公钥验签，部署方法见 [docs/feedback-relay.md](docs/feedback-relay.md)。未配置中继或连不上时，应用会保留表单内容，支持复制或调用系统分享。中继地址与签名由健康检查工作流发布，无需重新安装应用即可生效。
- 反馈会由中继创建为项目 Issue；公开仓库中标题、正文、节点地址和可选联系方式对所有人可见，请勿填写密码、token、身份证等敏感信息。
- 也可以手动提 Issue（模板已提供）或直接提 PR：在 `data/github/nodes.json` 对应分类中添加节点，字段格式见 [docs/node-format.md](docs/node-format.md)。

新节点会先进入 `pending.json`，经过一次自动测速成功后自动加入正式列表。

## 数据来源

- 初始节点导入自 [AClon314/mirror-cn](https://github.com/AClon314/mirror-cn)（MIT），已清理失效节点
- 持续自动同步来源仓库，见 [data/github/sources.json](data/github/sources.json)
- 公益节点由社区维护，可能随时失效，请务必实现失败自动切换

## 许可证

MIT
"""

    with open(README_FILE, "w", encoding="utf-8") as f:
        f.write(readme)

    print("✅ README 已动态生成")
    print(f"  更新时间: {checked_at}")
    print(f"  在线节点: {len(online)}")
    print(f"  不稳定节点: {len(unstable)}")
    print(f"  已失效归档: {len(graveyard['nodes'])}")


if __name__ == "__main__":
    main()
