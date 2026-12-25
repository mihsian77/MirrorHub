#!/usr/bin/env python3
"""生成 bootstrap.json —— 客户端冷启动用的小体积引导文件

问题：目标用户的网络环境常常连 GitHub Pages / raw 都打不开，客户端启动时如果
第一步就要拉 mirrors.json（几十 KB，还要先找到可用节点），很容易直接卡死。

做法：巡检时额外产出一份几 KB 的引导文件，只放最稳的几条通用代理。
客户端先用其中一条拼 fetch_path 去拉完整的 mirrors.json；全挂就用安装包里
自带的数据快照。这样冷启动不依赖任何单点。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from jsonio import load_json
from layout import data_path, save_published_json
from contract import SCHEMA_VERSION
from domain_utils import spread_by_apex
from allowlist import load_allowed_apex, load_blocked_domains, filter_excluded

HERE = os.path.dirname(os.path.abspath(__file__))
MIRRORS_FILE = data_path("mirrors.json")
STATUS_FILE = data_path("status.json")
OUTPUT_FILE = data_path("bootstrap.json")

MAX_BOOTSTRAP_NODES = 8
MIN_HISTORY = 2          # 至少跑过两轮，避免刚发现的节点被当成"最稳"
MAX_PER_TLD = 2          # 同一 TLD 最多占几条：.xyz 那批已知多半同后端，别把名额押上去
FETCH_PATH = "https://mirrorhub-feedback.netlify.app/v1/data/mirrors.json"


def limit_by_tld(items, limit, max_per_tld=MAX_PER_TLD):
    """按 TLD 限流。apex 分散挡不住「不同注册域指向同一后端」的情况，
    已知 .xyz 簇就是这种，这里用 TLD 配额兜一层，宁可延迟略高也别押注单一后端。"""
    out, counts = [], {}
    for it in items:
        tld = (it.get("domain") or "").rsplit(".", 1)[-1].lower()
        if counts.get(tld, 0) >= max_per_tld:
            continue
        out.append(it)
        counts[tld] = counts.get(tld, 0) + 1
        if len(out) >= limit:
            break
    return out


def select_nodes(mirrors, status, max_nodes=MAX_BOOTSTRAP_NODES, min_history=MIN_HISTORY):
    """挑能拼任意 URL、且跑过若干轮的通用代理，按延迟取前几条"""
    status_nodes = (status or {}).get("nodes", {}) or {}
    candidates = []
    for n in (mirrors or {}).get("nodes", []) or []:
        if n.get("category") != "universal_proxy":
            continue
        if "raw" not in (n.get("capabilities") or []):
            continue
        if n.get("range_ok") is False:
            continue
        tpl = n.get("url_template") or ""
        if "{github_url}" not in tpl:
            continue
        hist = (status_nodes.get(n.get("id")) or {}).get("history") or []
        if len(hist) < min_history:
            continue
        candidates.append(n)

    # 全是新节点时不能交出空文件，退化成不卡轮次
    if not candidates:
        for n in (mirrors or {}).get("nodes", []) or []:
            if n.get("category") == "universal_proxy" and \
                    "raw" in (n.get("capabilities") or []) and \
                    n.get("range_ok") is not False and \
                    "{github_url}" in (n.get("url_template") or ""):
                candidates.append(n)

    candidates.sort(key=lambda x: (
        0 if x.get("range_ok") is True else 1,
        x.get("latency_ms") or 99999,
    ))
    # 按注册域分散：同域多个子域一起挂的情况很常见（gh-proxy.org 下面就有好几条），
    # 冷启动把 8 条名额都压在同一个域上等于只有一个节点。
    spread = spread_by_apex(candidates, max_nodes * 3, key=lambda x: x.get("domain") or x.get("url"))
    return limit_by_tld(spread, max_nodes)


def build_payload(mirrors, status, max_nodes=MAX_BOOTSTRAP_NODES):
    picked = select_nodes(mirrors, status, max_nodes)
    return {
        "schema_version": SCHEMA_VERSION,
        "source": "MirrorHub",
        "source_url": "https://mirrorhub-feedback.netlify.app",
        "license": "MIT",
        "attribution_required": True,
        "attribution_text": "节点由 MirrorHub 提供",
        "attribution_url": "https://mirrorhub-feedback.netlify.app",
        "updated_at": (status or {}).get("checked_at", "未知"),
        "purpose": "客户端冷启动引导：用这里的节点拼 fetch_path 拉 mirrors.json；"
                   "全部失败时回退到安装包内置的数据快照。",
        "fetch_path": FETCH_PATH,
        "fallback_policy": "按 latency 升序依次尝试，单个节点超时或内容不符就换下一条；"
                           "不要只用一个节点，也不要假设直连 GitHub 可用。",
        "allowlist_policy": "只从 scripts/domain_allowlist.json 白名单注册域内的节点中挑选；scripts/domain_blocklist.json 内的节点不会收录。",
        "count": len(picked),
        "nodes": [
            {
                "id": n.get("id"),
                "url": n.get("url"),
                "url_template": n.get("url_template"),
                "latency_ms": n.get("latency_ms"),
            }
            for n in picked
        ],
    }


def main():
    mirrors = load_json(MIRRORS_FILE, {"nodes": []})
    status = load_json(STATUS_FILE, {"nodes": {}, "checked_at": "未知"})
    allowed_apex = load_allowed_apex()
    blocked_domains = load_blocked_domains()
    kept, skipped = filter_excluded(mirrors.get("nodes") or [], allowed_apex, blocked_domains)
    payload = build_payload(dict(mirrors, nodes=kept), status)
    save_published_json(OUTPUT_FILE, payload, "bootstrap.json")

    size = os.path.getsize(OUTPUT_FILE)
    print(f"✅ bootstrap.json 已生成：{payload['count']} 个节点，{size} 字节（黑名单/白名单外跳过 {len(skipped)} 个）")
    for n in payload["nodes"]:
        print(f"   {n['latency_ms']}ms  {n['id']}  {n['url']}")


if __name__ == "__main__":
    main()
