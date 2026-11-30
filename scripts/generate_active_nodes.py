#!/usr/bin/env python3
"""生成 active-nodes.json
只包含在线节点的完整信息（id, name, domain, category, latency_ms），按延迟升序排列。
供其他项目（如 EmuHub-CN）远程拉取，一次请求即可获得可用节点列表。
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from domain_utils import apex, spread_by_apex

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = os.path.join(HERE, "..", "nodes.json")
STATUS_FILE = os.path.join(HERE, "..", "status.json")
OUTPUT_FILE = os.path.join(HERE, "..", "active-nodes.json")

MAX_NODES = 20  # 最多返回 20 个最快的在线节点

# 各能力对应的 URL 拼法，下游照着拼即可，不用翻代码猜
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
    status = load_json(STATUS_FILE, {"nodes": {}, "checked_at": "未知"})

    # 展平所有节点
    all_nodes = {}
    for cat_name, cat in config["categories"].items():
        for n in cat["nodes"]:
            all_nodes[n["id"]] = (cat_name, n)

    # 只输出内容校验通过的在线节点，按延迟排序
    active = []
    seen_domains = set()
    for nid, e in status["nodes"].items():
        if e["status"] != "online" or not e.get("verified") or nid not in all_nodes:
            continue
        cat, n = all_nodes[nid]
        lat = e.get("avg_latency_ms") or e.get("latency_ms") or 99999
        # 从 url 提取 domain
        domain = n["url"].replace("https://", "").replace("http://", "").rstrip("/")
        if domain in seen_domains:
            continue
        seen_domains.add(domain)
        active.append({
            "id": n["id"],
            "name": n["name"],
            "domain": domain,
            "apex": apex(domain),
            "category": cat,
            "latency_ms": lat,
            "bandwidth_mbps": e.get("bandwidth_mbps"),
            "capabilities": e.get("capabilities") or [],
            "verified": True
        })

    active.sort(key=lambda x: x["latency_ms"])
    total_verified = len(active)
    active = spread_by_apex(active, MAX_NODES, key=lambda n: n["domain"])
    distinct_apexes = len({n["apex"] for n in active})  # 描述输出列表，不含未入选节点

    output = {
        "source": "MirrorHub",
        "source_url": "https://github.com/mihsian77/MirrorHub",
        "license": "MIT",
        "attribution_required": True,
        "attribution_text": "节点由 MirrorHub 提供",
        "attribution_url": "https://github.com/mihsian77/MirrorHub",
        "usage_policy": "欢迎接入使用，但请在产品 UI 中保留来源声明。二次分发需遵守 MIT 协议并保留版权声明。",
        "updated_at": status.get("checked_at", "未知"),
        "verified_policy": "列表内节点均通过内容校验（拉取真实 GitHub 文件并比对返回内容），仅凭 HTTP 200 的站点不会被收录。",
        "selection_policy": "按延迟排序后做注册域分散：第一轮每个注册域各取一条，所有注册域取过之后才回填第二条。目的是避免同一个可失效单元用多个域名占满前排——同注册域的子域（cdn./v6./edgeone. 这类）共用一套后端。",
        "contract": URL_CONTRACT,
        "total_verified": total_verified,
        "distinct_domains": distinct_apexes,
        "total_online": len(active),
        "nodes": active
    }

    with open(OUTPUT_FILE, "w", encoding="utf-8") as f:
        json.dump(output, f, ensure_ascii=False, indent=2)

    print(f"✅ active-nodes.json 已生成")
    print(f"  校验通过节点: {total_verified} 个，输出前 {len(active)} 个（覆盖 {distinct_apexes} 个注册域）")
    print(f"  更新时间: {output['updated_at']}")
    if active:
        top = ", ".join(f"{n['domain']}({n['latency_ms']}ms)" for n in active[:3])
        print(f"  Top 3: {top}")


if __name__ == "__main__":
    main()
