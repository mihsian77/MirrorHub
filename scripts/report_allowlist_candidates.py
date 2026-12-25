#!/usr/bin/env python3
"""只读报告：列出白名单外已通过内容与分段校验的候选节点。

不做任何晋升或写文件操作；维护者根据报告人工决定是否把注册域加入
scripts/domain_allowlist.json，然后下一轮巡检生成器才会收录。
"""
import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from allowlist import is_blocked_node, load_allowed_apex, load_blocked_domains
from domain_utils import apex, host_of
from jsonio import load_json
from layout import data_path

NODES_FILE = data_path("nodes.json")
STATUS_FILE = data_path("status.json")


def collect_candidates(nodes_config, status, allowed_apex, blocked_domains):
    """返回 (候选列表, 缺分段结论的已验证节点数)。"""
    index = {}
    for cat_name, cat in (nodes_config.get("categories") or {}).items():
        for n in cat.get("nodes") or []:
            index[n["id"]] = (cat_name, n)

    candidates = []
    unknown_range = 0
    for nid, e in (status.get("nodes") or {}).items():
        if e.get("status") != "online" or not e.get("verified") or nid not in index:
            continue
        cat, n = index[nid]
        if e.get("range_ok") is not True:
            if e.get("range_ok") is None:
                unknown_range += 1
            continue
        host = host_of(n.get("url", ""))
        a = apex(host)
        if a in allowed_apex or is_blocked_node(n, blocked_domains):
            continue
        candidates.append({
            "id": nid,
            "domain": host,
            "apex": a,
            "category": cat,
            "latency_ms": e.get("avg_latency_ms") or e.get("latency_ms"),
            "bandwidth_mbps": e.get("bandwidth_mbps"),
            "capabilities": sorted(set(e.get("capabilities") or [])),
            "release_range_ok": e.get("release_range_ok"),
        })
    candidates.sort(key=lambda x: x["latency_ms"] if isinstance(x["latency_ms"], (int, float)) else 99999)
    return candidates, unknown_range


def main():
    parser = argparse.ArgumentParser(description="列出白名单外已通过内容与 Range 校验的候选节点（只读）")
    parser.add_argument("--json", action="store_true", help="输出 JSON")
    args = parser.parse_args()

    nodes_config = load_json(NODES_FILE, {"categories": {}})
    status = load_json(STATUS_FILE, {"nodes": {}})
    allowed_apex = load_allowed_apex()
    blocked_domains = load_blocked_domains()
    candidates, unknown_range = collect_candidates(nodes_config, status, allowed_apex, blocked_domains)

    if args.json:
        print(json.dumps({"count": len(candidates), "candidates": candidates}, ensure_ascii=False, indent=2))
        return

    print(f"白名单外候选（online + verified + range_ok=true）: {len(candidates)} 个")
    if unknown_range:
        print(f"另有 {unknown_range} 个已验证节点缺少 range_ok 结论，等下一轮巡检补测后再判断")
    if not candidates:
        return
    print(f"{'ID':32} {'域名':30} {'Apex':18} {'延迟':>6} {'带宽':>8} 能力")
    for c in candidates:
        lat = f"{c['latency_ms']}ms" if c["latency_ms"] else "-"
        bw = f"{c['bandwidth_mbps']}MB/s" if c["bandwidth_mbps"] else "-"
        caps = ",".join(c["capabilities"]) or "-"
        print(f"{c['id']:32} {c['domain']:30} {c['apex']:18} {lat:>6} {bw:>8} {caps}")


if __name__ == "__main__":
    main()
