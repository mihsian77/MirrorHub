#!/usr/bin/env python3
"""MirrorHub 节点同步脚本

发现新节点的两条通道：
1. 来源清单（sources.json）：按 extract_method 拉取文本提取域名
   - regex_domains: 代理前缀+github.com 模式（精确）
   - regex_domains_generic: 任意 https 域名（宽泛，测速兜底淘汰）
2. GitHub Code Search：按 code_search_keywords 搜索包含代理域名的代码仓库，
   自动发现新节点项目并提取域名（workflow 用内置 GITHUB_TOKEN，本地无 token 时跳过）

新域名统一进入 pending.json，由 test_nodes.py 测速验证后转 active。
"""
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone, timedelta

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from jsonio import load_json
from layout import data_path, save_published_json
from allowlist import load_blocked_domains, filter_blocked_domains

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = data_path("nodes.json")
PENDING_FILE = data_path("pending.json")
GRAVEYARD_FILE = data_path("graveyard.json")

# 已退役域名在这么多天内不再回填 pending（与 update_status 的淘汰口径配套）
DEAD_BLOCK_DAYS = 30
SOURCES_FILE = data_path("sources.json")

# 非代理域名黑名单：GitHub 官方、包源、常见无关站点（generic 提取用）
EXCLUDE_DOMAINS = {
    "github.com", "raw.githubusercontent.com", "gist.github.com",
    "api.github.com", "codeload.github.com", "objects.githubusercontent.com",
    "githubusercontent.com", "avatars.githubusercontent.com",
    "camo.githubusercontent.com", "user-images.githubusercontent.com",
    "github.githubassets.com", "github.io", "github.blog",
    "pypi.org", "mirrors.aliyun.com", "mirrors.cloud.tencent.com",
    "pypi.mirrors.ustc.edu.cn", "mirrors.ustc.edu.cn", "mirrors.sustech.edu.cn",
    "anaconda.com", "conda.io",
    "example.com", "google.com", "googleapis.com", "youtube.com", "wikipedia.org",
    "cloudflare.com", "cloudflareinsights.com", "static.cloudflareinsights.com",
    "jsdelivr.net", "unpkg.com", "npmjs.com", "gitee.com", "gitlab.com",
    "bing.com", "baidu.com", "qq.com", "weixin.qq.com", "w3.org", "mozilla.org",
    "schema.org", "googletagmanager.com", "pagead2.googlesyndication.com",
    "optout.networkadvertising.org", "moretools.app", "moregames.app",
    "docker.com", "hub.docker.com", "microsoft.com", "apple.com",
    "amazon.com", "aws.amazon.com",
    # 自动发现噪声：开发/部署平台、无关网站
    "chromium.org", "crbug.com", "apps.apple.com", "chromewebstore.google.com",
    "console.cloud.google.com", "deploy.workers.cloudflare.com",
    "dash.cloudflare.com", "dns.google", "domain.com", "addons.mozilla.org",
    "api.star-history.com", "docker-proxy.example.com", "crashmc.com",
    # 误入榜单：非 GitHub 加速代理 / 成人内容站点
    "web.archive.org", "adult.contents.fc2.com",
}

# 域名黑名单，命中直接跳过（用于 generic 提取的轻量预筛）
GENERIC_EXCLUDE_SUFFIXES = (".github.io", ".jsdelivr.net", ".googleapis.com", ".cloudfront.net")




def clean_domain(raw: str) -> str:
    """去掉域名尾部误带的分隔符/标点"""
    return re.sub(r'[)\]},;。，；、]+$', '', raw).lower()


def extract_domains_from_text(text: str) -> set:
    """精确提取：代理前缀 + /https://github.com 或 /github.com/ 模式"""
    domains = set()
    for m in re.finditer(r'https?://([a-zA-Z0-9.-]+\.[a-zA-Z]{2,})/https?://github\.com', text):
        domain = clean_domain(m.group(1))
        if domain not in EXCLUDE_DOMAINS:
            domains.add(domain)
    for m in re.finditer(r'https?://([a-zA-Z0-9.-]+\.[a-zA-Z]{2,})/github\.com/', text):
        domain = clean_domain(m.group(1))
        if domain not in EXCLUDE_DOMAINS:
            domains.add(domain)
    return domains


def extract_domains_generic(text: str) -> set:
    """宽泛提取：所有 https URL 的域名，排除黑名单。

    抓进来的非代理域名会经测速淘汰（raw/release 探测失败→pending→graveyard），
    所以这里只需要挡住明显的无关系统域名。
    """
    domains = set()
    for m in re.finditer(r'https?://([a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+)', text):
        domain = clean_domain(m.group(1))
        if domain.startswith("www."):
            domain = domain[4:]
        if not domain or domain in EXCLUDE_DOMAINS:
            continue
        if domain.endswith(GENERIC_EXCLUDE_SUFFIXES):
            continue
        # 只收标准域名形态（至少两段），避免 IP/内网
        if domain.count(".") >= 1 and domain[-1].isalpha():
            domains.add(domain)
    return domains


def _collect_domains_from_repos(items: list) -> set:
    """从仓库搜索结果里抓 README 域名（自动发现通道共用）"""
    domains = set()
    for repo in items:
        full = repo.get("full_name", "")
        branch = repo.get("default_branch", "main")
        if not full:
            continue
        found = set()
        for b in {branch, "main", "master"}:
            try:
                rreq = urllib.request.Request(
                    f"https://raw.githubusercontent.com/{full}/{b}/README.md",
                    headers={"User-Agent": "MirrorHub-Sync/1.0"},
                )
                with urllib.request.urlopen(rreq, timeout=15) as rresp:
                    text = rresp.read().decode("utf-8", errors="ignore")
                found = extract_domains_generic(text)
                if found:
                    break
            except Exception:
                continue
        if found:
            print(f"    → {full}: +{len(found)} 域名")
            domains |= found
    return domains


def code_search_domains(sources_cfg: dict) -> set:
    """自动发现：GitHub repo search 搜代理相关项目 → 抓 README 提取新节点。

    用 repo search（认证 30 req/min）而不是 code search（10 req/min，runner IP
    极易 429）。搜到的新仓库打印出来，域名统一进 pending 测速验证。
    workflow 用内置 GITHUB_TOKEN；本地无 token 时跳过。
    """
    token = os.environ.get("GITHUB_TOKEN", "")
    keywords = sources_cfg.get("code_search_keywords", [])
    if not token:
        print("  ⏭ 无 GITHUB_TOKEN，跳过自动发现（workflow 中自动启用）")
        return set()
    if not keywords:
        print("  ⏭ code_search_keywords 为空，跳过自动发现")
        return set()

    domains = set()
    print(f"\n自动发现（repo search，{len(keywords)} 个关键词）:")
    for kw in keywords:
        q = urllib.parse.quote(kw)
        req = urllib.request.Request(
            f"https://api.github.com/search/repositories?q={q}&sort=updated&per_page=5",
            headers={
                "Authorization": f"Bearer {token}",
                "Accept": "application/vnd.github+json",
                "User-Agent": "MirrorHub-Sync/1.0",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                data = json.load(resp)
            items = data.get("items", [])
            print(f"  「{kw}」: {len(items)} 个仓库")
            domains |= _collect_domains_from_repos(items)
        except urllib.error.HTTPError as e:
            if e.code == 429:
                print(f"  ❌「{kw}」: 429 限流，等待 60s 重试一次")
                time.sleep(60)
                try:
                    with urllib.request.urlopen(req, timeout=20) as resp:
                        data = json.load(resp)
                    domains |= _collect_domains_from_repos(data.get("items", []))
                except Exception as e2:
                    print(f"  ❌「{kw}」重试失败: {e2}")
            else:
                print(f"  ❌「{kw}」: {e}")
        except Exception as e:
            print(f"  ❌「{kw}」: {e}")
        time.sleep(2)  # repo search 30 req/min，留余量

    # 自动发现噪声大：只保留带代理/托管特征词的域名，其余交给人工来源清单
    hint = ("gh", "proxy", "mirror", "git", "hub")
    filtered = {d for d in domains if any(h in d for h in hint)}
    dropped = len(domains) - len(filtered)
    if dropped:
        print(f"  ⏭ 自动发现过滤：丢弃 {dropped} 个无明显代理特征的域名")
    return filtered


def generate_node_id(domain: str) -> str:
    """从域名生成节点 ID，转义连字符避免与点号分隔的域名碰撞。"""
    return domain.replace("-", "--").replace(".", "-").replace("/", "-").strip("-")


def recently_dead_domains(graveyard, since_str):
    """graveyard 里 removed_at >= since 的域名集合（用于阻止回填）"""
    domains = set()
    for node in graveyard.get("nodes", []):
        removed_at = node.get("removed_at", "")
        if not removed_at or removed_at < since_str:
            continue
        url = node.get("url", "").rstrip("/")
        domain = re.sub(r'^https?://', '', url).split("/")[0].lower()
        if domain:
            domains.add(domain)
    return domains


def main():
    now = datetime.now(timezone.utc)
    now_str = now.strftime("%Y-%m-%dT%H:%M:%SZ")
    block_since = (now - timedelta(days=DEAD_BLOCK_DAYS)).strftime("%Y-%m-%dT%H:%M:%SZ")
    sources = load_json(SOURCES_FILE, {"sources": []})
    nodes_config = load_json(NODES_FILE, {"categories": {}})
    pending = load_json(PENDING_FILE, {"nodes": []})

    # 收集已有节点的域名
    existing_domains = set()
    for cat_data in nodes_config["categories"].values():
        for node in cat_data["nodes"]:
            url = node["url"].rstrip("/")
            domain = re.sub(r'^https?://', '', url).split("/")[0].lower()
            existing_domains.add(domain)
    for node in pending["nodes"]:
        url = node["url"].rstrip("/")
        domain = re.sub(r'^https?://', '', url).split("/")[0].lower()
        existing_domains.add(domain)

    # graveyard 里的域名不再回填，否则 pending 淘汰多少、下一轮同步原样加回来
    blocked_domains = recently_dead_domains(load_json(GRAVEYARD_FILE, {"nodes": []}), block_since)
    opt_out_domains = load_blocked_domains()
    existing_domains |= blocked_domains | opt_out_domains
    blocked = len(blocked_domains)

    print(f"已有节点域名: {len(existing_domains)} 个（其中 {blocked} 个为近期退役、{len(opt_out_domains)} 个为 opt-out，不再回填）")

    new_domains = set()
    # 通道 1：来源清单
    for source in sources.get("sources", []):
        if not source.get("enabled", True):
            continue
        name = source.get("name", "?")
        method = source.get("extract_method", "regex_domains")
        print(f"\n同步来源: {name}（{method}）")
        try:
            # 直录域名：sources.json 条目可直接给 domains 列表（裸域名/少量已知节点）
            declared = source.get("domains")
            if declared:
                domains = {clean_domain(d) for d in declared if d}
            else:
                req = urllib.request.Request(source["file_url"], headers={"User-Agent": "MirrorHub-Sync/1.0"})
                text = urllib.request.urlopen(req, timeout=20).read().decode("utf-8", errors="ignore")
                domains = (extract_domains_generic(text) if method == "regex_domains_generic"
                           else extract_domains_from_text(text))
            new_count = 0
            for d in domains:
                if d not in existing_domains and d not in new_domains:
                    new_domains.add(d)
                    new_count += 1
            print(f"  提取到 {len(domains)} 个域名，其中 {new_count} 个是新的")
        except Exception as e:
            print(f"  ❌ 同步失败: {e}")

    # 通道 2：Code Search 自动发现
    cs_domains = code_search_domains(sources)
    if cs_domains:
        cs_new = {d for d in cs_domains if d not in existing_domains and d not in new_domains}
        print(f"  Code Search 新增: {len(cs_new)} 个")
        new_domains |= cs_new

    # 维护者明确要求移除的域名（domain_blocklist.json）永远不再回填
    dropped_blocked = len(new_domains) - len(filter_blocked_domains(new_domains, opt_out_domains))
    if dropped_blocked:
        print(f"  ⏭ opt-out 黑名单跳过 {dropped_blocked} 个域名")
    new_domains = filter_blocked_domains(new_domains, opt_out_domains)

    # 新节点加入 pending
    added = 0
    for domain in sorted(new_domains):
        nid = generate_node_id(domain)
        if any(n["id"] == nid for n in pending["nodes"]):
            continue
        pending["nodes"].append({
            "id": nid,
            "name": domain.split(".")[0].capitalize(),
            "url": f"https://{domain}",
            "supports": ["release", "archive", "blob", "raw", "clone"],
            "category": "universal_proxy",
            "added_at": now_str,
            "source": "auto_sync",
        })
        added += 1

    pending["updated_at"] = now_str
    save_published_json(PENDING_FILE, pending, "pending.json")

    print(f"\n同步完成：发现 {len(new_domains)} 个新域名，加入 pending {added} 个")
    if new_domains:
        print("新域名列表：")
        for d in sorted(new_domains):
            print(f"  - {d}")


if __name__ == "__main__":
    main()
