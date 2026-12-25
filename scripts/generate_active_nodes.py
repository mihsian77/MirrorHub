#!/usr/bin/env python3
"""生成 active-nodes.json
只包含在线节点的完整信息（id, name, domain, category, latency_ms），优先分段校验通过、同组按延迟升序排列。
供其他项目远程拉取，一次请求即可获得可用节点列表。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from domain_utils import apex, spread_by_apex
from jsonio import load_json
from layout import data_path, save_published_json
from contract import SCHEMA_VERSION, URL_CONTRACT, is_contract_form
from allowlist import load_allowed_apex, load_blocked_domains, is_blocked_node
from health import public_health_fields

skipped_non_allowlisted = 0  # 白名单外被跳过的节点计数
skipped_blocked = 0  # 黑名单（opt-out）被跳过的节点计数

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = data_path("nodes.json")
STATUS_FILE = data_path("status.json")
OUTPUT_FILE = data_path("active-nodes.json")

MAX_NODES = 40  # 最多返回 40 个最快的在线节点，按注册域分散后再截断

# 域名后缀（注册域）白名单：不在此表的域名一律不进清单（防自动收录带入陌生域名）。
# 与 scripts/sign_manifests.py 的签发终检、App 侧 DOMAIN_SUFFIX_ALLOWLIST 同源。
ALLOWLIST_FILE = os.path.join(HERE, "domain_allowlist.json")




def main():
    global skipped_non_allowlisted, skipped_blocked
    config = load_json(NODES_FILE, {"categories": {}})
    allowed_apex = load_allowed_apex()
    blocked_domains = load_blocked_domains()
    status = load_json(STATUS_FILE, {"nodes": {}, "checked_at": "未知"})

    # 展平所有节点；只收「域名 + 原始 URL」形态的类目
    # cdn_raw（jsDelivr 等）不吃 contract 里的默认模板，混进来下游拼出来就是 404
    all_nodes = {}
    for cat_name, cat in config["categories"].items():
        if not is_contract_form(cat.get("default_url_template")):
            continue
        for n in cat["nodes"]:
            all_nodes[n["id"]] = (cat_name, n)

    # 只输出内容校验通过的在线节点，按延迟排序
    active = []
    seen_domains = set()
    for nid, e in status["nodes"].items():
        if e["status"] != "online" or not e.get("verified") or nid not in all_nodes:
            continue
        # 服务端已确认分段响应伪总长的节点不进入快速清单，避免客户端把它当分片源
        if e.get("range_ok") is False:
            continue
        cat, n = all_nodes[nid]
        lat = e.get("avg_latency_ms") or e.get("latency_ms") or 99999
        # 从 url 提取 domain
        domain = n["url"].replace("https://", "").replace("http://", "").rstrip("/")
        if domain in seen_domains:
            continue
        if is_blocked_node(n, blocked_domains):
            skipped_blocked += 1
            continue
        if allowed_apex and apex(domain) not in allowed_apex:
            skipped_non_allowlisted += 1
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
            "verified": True,
            **public_health_fields(e),
        })

    # 分段校验通过的排在未知/未测之前；同组内仍按延迟排序
    active.sort(key=lambda x: (0 if x.get("range_ok") is True else 1, x["latency_ms"]))
    total_verified = len(active)
    active = spread_by_apex(active, MAX_NODES, key=lambda n: n["domain"])
    distinct_apexes = len({n["apex"] for n in active})  # 描述输出列表，不含未入选节点

    output = {
        "source": "MirrorHub",
        "source_url": "https://mirrorhub-feedback.netlify.app",
        "license": "MIT",
        "attribution_required": True,
        "attribution_text": "节点由 MirrorHub 提供",
        "attribution_url": "https://mirrorhub-feedback.netlify.app",
        "usage_policy": "欢迎接入使用，但请在产品 UI 中保留来源声明。二次分发需遵守 MIT 协议并保留版权声明。",
        "updated_at": status.get("checked_at", "未知"),
        "verified_policy": "列表内节点均通过内容校验（拉取真实 GitHub 文件并比对返回内容），仅凭 HTTP 200 的站点不会被收录。具备分段校验结论的节点中，返回伪 Content-Range 或总长不符的不会进入列表；未取得结论的节点保留兼容。",
        "selection_policy": "只收录通用前缀代理（域名 + 原始 GitHub URL 拼法），可用 contract 里的模板直接拼接；CDN 直连类节点（URL 形态不同）只在 mirrors.json 提供。候选先按分段校验结论分组（通过优先，未知其次），同组按延迟排序，再按注册域分散取前 N 条：第一轮每个注册域各取一条，所有注册域取过之后才回填第二条。目的是避免同一个可失效单元用多个域名占满前排——同注册域的子域（cdn./v6./edgeone. 这类）共用一套后端。",
        "schema_version": SCHEMA_VERSION,
        "contract": URL_CONTRACT,
        "total_verified": total_verified,
        "distinct_domains": distinct_apexes,
        "total_online": len(active),
        "nodes": active
    }

    save_published_json(OUTPUT_FILE, output, "active-nodes.json")

    print("✅ active-nodes.json 已生成")
    if skipped_blocked:
        print(f"  ⚠️ 黑名单跳过: {skipped_blocked} 个（见 scripts/domain_blocklist.json）")
    if skipped_non_allowlisted:
        print(f"  ⚠️ 白名单外跳过: {skipped_non_allowlisted} 个（见 scripts/domain_allowlist.json）")
    print(f"  校验通过节点: {total_verified} 个，输出前 {len(active)} 个（覆盖 {distinct_apexes} 个注册域）")
    print(f"  更新时间: {output['updated_at']}")
    if active:
        top = ", ".join(f"{n['domain']}({n['latency_ms']}ms)" for n in active[:3])
        print(f"  Top 3: {top}")


if __name__ == "__main__":
    main()
