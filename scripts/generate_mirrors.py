#!/usr/bin/env python3
"""生成 mirrors.json —— 给下游用的能力矩阵
与 active-nodes.json 的差别：
  active-nodes 是"最快的前若干个"，方便一次拉取直接用；
  mirrors.json 是全量校验通过节点 + 每个节点支持哪些能力（raw / release / clone / api），
  供不同形态的客户端（桌面下载器、浏览器扩展、App）按自己需要的能力挑节点。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from jsonio import load_json
from layout import data_path, save_published_json
from contract import SCHEMA_VERSION, URL_CONTRACT, node_template
from domain_utils import apex
from allowlist import load_allowed_apex, load_blocked_domains, is_allowed_node, is_blocked_node
from health import public_health_fields

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = data_path("nodes.json")
STATUS_FILE = data_path("status.json")
OUTPUT_FILE = data_path("mirrors.json")

# 与 scripts/check_freshness.py 的 --max-age-hours 默认值保持一致：页面据此判断数据是否陈旧
FRESHNESS_HOURS = 14




def main():
    config = load_json(NODES_FILE, {"categories": {}})
    status = load_json(STATUS_FILE, {"nodes": {}})

    index = {}
    for cat_name, cat in config["categories"].items():
        for n in cat["nodes"]:
            index[n["id"]] = (cat_name, n, cat)

    allowed_apex = load_allowed_apex()
    blocked_domains = load_blocked_domains()
    nodes = []
    skipped_non_allowlisted = []
    skipped_blocked = []
    seen_domains = set()
    for nid, e in status["nodes"].items():
        if e.get("status") != "online" or not e.get("verified") or nid not in index:
            continue
        cat, n, cat_cfg = index[nid]
        domain = n["url"].replace("https://", "").replace("http://", "").rstrip("/")
        if domain in seen_domains:
            continue
        seen_domains.add(domain)
        entry = {
            "id": nid,
            "url": n["url"].rstrip("/"),
            "domain": domain,
            "apex": apex(domain),
            "category": cat,
            "latency_ms": e.get("avg_latency_ms") or e.get("latency_ms"),
            "bandwidth_mbps": e.get("bandwidth_mbps"),
            "capabilities": sorted(set(e.get("capabilities") or [])),
            "url_template": node_template(cat_cfg, n),
            **public_health_fields(e),
        }
        if is_blocked_node(entry, blocked_domains):
            skipped_blocked.append(nid)
            continue
        if not is_allowed_node(entry, allowed_apex):
            skipped_non_allowlisted.append(nid)
            continue
        nodes.append(entry)

    # 分段校验通过的排前面；Range 异常的沉到后面但不删，客户端仍可单流使用
    nodes.sort(key=lambda x: (
        0 if x.get("range_ok") is True else (2 if x.get("range_ok") is False else 1),
        x["latency_ms"] or 99999,
    ))

    by_cap = {cap: 0 for cap in URL_CONTRACT}
    for n in nodes:
        for cap in n["capabilities"]:
            if cap in by_cap:
                by_cap[cap] += 1

    output = {
        "schema_version": SCHEMA_VERSION,
        "source": "MirrorHub",
        "source_url": "https://mirrorhub-feedback.netlify.app",
        "license": "MIT",
        "attribution_required": True,
        "attribution_text": "节点由 MirrorHub 提供",
        "attribution_url": "https://mirrorhub-feedback.netlify.app",
        "updated_at": status.get("checked_at", "未知"),
        "verified_policy": "仅收录通过内容校验的节点：实际拉取 GitHub 上的已知文件并与预期内容比对，"
                           "返回落地页、软 404 或内容不符的一律不收录。",
        "usage_policy": "欢迎接入使用，请在产品 UI 中保留来源声明；二次分发需遵守 MIT 协议。",
        "allowlist_policy": "只收录 scripts/domain_allowlist.json 白名单注册域内、通过内容校验的节点；"
                            "自动巡检发现的陌生域名不会进入本清单。",
        "contract": URL_CONTRACT,
        "url_template_policy": "节点带 url_template 时必须按它拼：{node_url} 换成节点 url，"
                               "{github_url} 换成原始 GitHub URL，{owner}/{repo}/{ref}/{path} 按需替换。"
                               "没带 url_template 的节点才套 contract 里的默认模板；cdn_raw（jsDelivr 这类）"
                               "用 /gh/{owner}/{repo}@{ref}/{path}，套默认模板会 404。",
        "count": len(nodes),
        "freshness_hours": FRESHNESS_HOURS,
        "by_capability": by_cap,
        "nodes": nodes,
    }

    save_published_json(OUTPUT_FILE, output, "mirrors.json")

    print(f"✅ mirrors.json 已生成：{len(nodes)} 个节点（黑名单跳过 {len(skipped_blocked)} 个，白名单外跳过 {len(skipped_non_allowlisted)} 个）")
    print("  按能力: " + ", ".join(f"{k}={v}" for k, v in by_cap.items()))


if __name__ == "__main__":
    main()
