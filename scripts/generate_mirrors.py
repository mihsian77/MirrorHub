#!/usr/bin/env python3
"""生成 mirrors.json —— 给下游用的能力矩阵
与 active-nodes.json 的差别：
  active-nodes 是"最快的前若干个"，方便一次拉取直接用；
  mirrors.json 是全量校验通过节点 + 每个节点支持哪些能力（raw / release / clone / api），
  供不同形态的客户端（桌面下载器、浏览器扩展、App）按自己需要的能力挑节点。
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = os.path.join(HERE, "..", "nodes.json")
STATUS_FILE = os.path.join(HERE, "..", "status.json")
OUTPUT_FILE = os.path.join(HERE, "..", "mirrors.json")

SCHEMA_VERSION = "1"

URL_CONTRACT = {
    "raw": "{node}/https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}",
    "release": "{node}/https://github.com/{owner}/{repo}/releases/download/{tag}/{file}",
    "clone": "git clone {node}/https://github.com/{owner}/{repo}.git",
    "api": "{node}/https://api.github.com/{path}",
}


def load_json(path, default=None):
    if os.path.exists(path):
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    return default if default is not None else {}


def main():
    config = load_json(NODES_FILE, {"categories": {}})
    status = load_json(STATUS_FILE, {"nodes": {}})

    index = {}
    for cat_name, cat in config["categories"].items():
        for n in cat["nodes"]:
            index[n["id"]] = (cat_name, n)

    nodes = []
    seen_domains = set()
    for nid, e in status["nodes"].items():
        if e.get("status") != "online" or not e.get("verified") or nid not in index:
            continue
        cat, n = index[nid]
        domain = n["url"].replace("https://", "").replace("http://", "").rstrip("/")
        if domain in seen_domains:
            continue
        seen_domains.add(domain)
        nodes.append({
            "id": nid,
            "url": n["url"].rstrip("/"),
            "domain": domain,
            "category": cat,
            "latency_ms": e.get("avg_latency_ms") or e.get("latency_ms"),
            "bandwidth_mbps": e.get("bandwidth_mbps"),
            "capabilities": sorted(set(e.get("capabilities") or [])),
        })

    nodes.sort(key=lambda x: (x["latency_ms"] or 99999))

    by_cap = {cap: 0 for cap in URL_CONTRACT}
    for n in nodes:
        for cap in n["capabilities"]:
            if cap in by_cap:
                by_cap[cap] += 1

    output = {
        "schema_version": SCHEMA_VERSION,
        "source": "MirrorHub",
        "source_url": "https://github.com/mihsian77/MirrorHub",
        "license": "MIT",
        "updated_at": status.get("checked_at", "未知"),
        "verified_policy": "仅收录通过内容校验的节点：实际拉取 GitHub 上的已知文件并与预期内容比对，"
                           "返回落地页、软 404 或内容不符的一律不收录。",
        "usage_policy": "欢迎接入使用，请在产品 UI 中保留来源声明；二次分发需遵守 MIT 协议。",
        "contract": URL_CONTRACT,
        "count": len(nodes),
        "by_capability": by_cap,
        "nodes": nodes,
    }

    with open(OUTPUT_FILE, "w", encoding="utf-8") as f:
        json.dump(output, f, ensure_ascii=False, indent=2)

    print(f"✅ mirrors.json 已生成：{len(nodes)} 个节点")
    print(f"  按能力: " + ", ".join(f"{k}={v}" for k, v in by_cap.items()))


if __name__ == "__main__":
    main()
