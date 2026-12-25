#!/usr/bin/env python3
"""MirrorHub 状态更新脚本
读取测速结果，更新 status.json，处理节点生命周期，自动排序，清理失效节点
输出 changes.json 用于飞书推送
"""
import os
import sys
from datetime import datetime, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from jsonio import load_json
from layout import data_path, save_published_json
from health import record_check
NODES_FILE = data_path("nodes.json")
STATUS_FILE = data_path("status.json")
PENDING_FILE = data_path("pending.json")
GRAVEYARD_FILE = data_path("graveyard.json")
TEST_RESULTS_FILE = data_path("test-results.json")
CHANGES_FILE = data_path("changes.json")

# 连续失败 N 次标记为 unstable
UNSTABLE_THRESHOLD = 3
# 连续失败 N 天标记为 dead（每6小时测一次，7天=28次）
DEAD_THRESHOLD = 28
# 内容校验失败（返回 HTML 落地页/软 404）属于证伪，不必等满 7 天，连续 2 次即可退役
CONTENT_REJECT_THRESHOLD = 2
# 待验证队列里的域名多久没测通就归档（每 6 小时一轮，14 天约 56 轮）
PENDING_TTL_DAYS = 14
# graveyard 里的域名多久内不再重新回填 pending
DEAD_BLOCK_DAYS = 30




def main():
    now = datetime.now(timezone.utc)
    now_str = now.strftime("%Y-%m-%dT%H:%M:%SZ")

    nodes_config = load_json(NODES_FILE, {"categories": {}})
    status = load_json(STATUS_FILE, {"nodes": {}, "summary": {}})
    pending = load_json(PENDING_FILE, {"nodes": []})
    graveyard = load_json(GRAVEYARD_FILE, {"nodes": []})
    # 历史数据里有同域名重复退役记录，按 id 保留最新一条，避免 graveyard 只增不收敛
    _seen = {}
    for _g in graveyard.get("nodes", []):
        _seen[_g.get("id")] = _g
    graveyard["nodes"] = list(_seen.values())
    test_results = load_json(TEST_RESULTS_FILE, {"results": []})

    changes = []  # 状态变化记录，用于飞书推送
    result_map = {r["id"]: r for r in test_results.get("results", [])}

    # 1. 更新正式节点状态
    dead_nodes = []
    for cat_name, cat_data in nodes_config["categories"].items():
        for node in cat_data["nodes"]:
            nid = node["id"]
            result = result_map.get(nid)

            # 初始化状态记录
            if nid not in status["nodes"]:
                status["nodes"][nid] = {
                    "status": "unverified",
                    "verified": False,
                    "verified_at": None,
                    "latency_ms": None,
                    "avg_latency_ms": None,
                    "consecutive_failures": 0,
                    "last_check": None,
                    "first_failed_at": None,
                    "history": [],
                    "checks_total": 0,
                    "checks_passed": 0,
                    "failure_reasons": {},
                    "last_verified_url": None,
                    "last_verified_http_status": None,
                    "range_ok": None,
                    "range_error": None,
                    "release_range_ok": None,
                    "release_range_error": None,
                }

            entry = status["nodes"][nid]
            entry["last_check"] = now_str
            record_check(entry, result)

            if result and result["status"] == "online":
                # 成功：只有内容校验通过才算可信在线
                old_status = entry["status"]
                entry["status"] = "online"
                entry["verified"] = bool(result.get("verified"))
                entry["verified_at"] = now_str if entry["verified"] else None
                latency = result.get("latency_ms")
                entry["latency_ms"] = latency
                entry["bandwidth_mbps"] = result.get("bandwidth_mbps")
                entry["capabilities"] = result.get("capabilities") or []
                entry["range_ok"] = result.get("range_ok")
                entry["range_error"] = result.get("range_error")
                entry["release_range_ok"] = result.get("release_range_ok")
                entry["release_range_error"] = result.get("release_range_error")
                entry["consecutive_failures"] = 0
                entry["first_failed_at"] = None
                # 计算平均延迟（最近10次）；延迟缺失时不入历史，避免 sum(None) 崩溃
                history = entry.get("history", [])
                if isinstance(latency, (int, float)):
                    history.append(latency)
                entry["history"] = history[-10:]
                entry["avg_latency_ms"] = round(sum(entry["history"]) / len(entry["history"])) if entry["history"] else None
                if old_status in ("unstable", "offline"):
                    changes.append({"id": nid, "type": "recovered", "from": old_status, "to": "online", "latency": latency})
            else:
                # 失败：verified 只代表"上一次校验通过过"，状态变了就不能继续为真，
                # 否则对外 status.json 里会出现 unstable + verified:true
                entry["verified"] = False
                entry["range_ok"] = None
                entry["range_error"] = None
                entry["release_range_ok"] = None
                entry["release_range_error"] = None
                entry["consecutive_failures"] = entry.get("consecutive_failures", 0) + 1
                if not entry.get("first_failed_at"):
                    entry["first_failed_at"] = now_str
                old_status = entry["status"]

                # 内容校验失败 = 站点被证伪（不是网络抖动），走快速退役路径
                if result and result.get("fail_reason") in ("html_landing", "content_mismatch"):
                    entry["content_failures"] = entry.get("content_failures", 0) + 1
                else:
                    entry["content_failures"] = 0

                if entry["consecutive_failures"] >= DEAD_THRESHOLD \
                        or entry.get("content_failures", 0) >= CONTENT_REJECT_THRESHOLD:
                    entry["status"] = "dead"
                    dead_nodes.append((nid, node, cat_name))
                    changes.append({"id": nid, "type": "dead", "from": old_status, "to": "dead",
                                    "failures": entry["consecutive_failures"],
                                    "reason": "内容校验不通过" if entry.get("content_failures", 0) >= CONTENT_REJECT_THRESHOLD else "连续测速失败"})
                elif entry["consecutive_failures"] >= UNSTABLE_THRESHOLD:
                    entry["status"] = "unstable"
                    if old_status == "online":
                        changes.append({"id": nid, "type": "unstable", "from": "online", "to": "unstable", "failures": entry["consecutive_failures"]})
                else:
                    # 失败但没到 unstable 阈值：验证通过过的算掉线，从没通过过的仍算未验证。
                    # 原先按 failures>0 判，consecutive_failures 在这个分支必然 ≥1，unverified 永远不可达。
                    entry["status"] = "unstable" if (entry.get("verified_at") or entry.get("history")) else "unverified"

    # graveyard 按 id 去重写入，同一域名反复死掉/回填会重复追加
    def graveyard_put(payload):
        graveyard["nodes"] = [g for g in graveyard["nodes"] if g.get("id") != payload.get("id")]
        graveyard["nodes"].append(payload)

    # 2. 处理彻底失效的节点：移入 graveyard，从 nodes.json 移除
    if dead_nodes:
        for nid, node, cat_name in dead_nodes:
            # 加入 graveyard
            graveyard_put({
                **node,
                "category": cat_name,
                "removed_at": now_str,
                "reason": f"连续 {DEAD_THRESHOLD} 次测速失败",
                "first_failed_at": status["nodes"][nid].get("first_failed_at")
            })
            # 从 nodes.json 移除
            cat_data = nodes_config["categories"][cat_name]
            cat_data["nodes"] = [n for n in cat_data["nodes"] if n["id"] != nid]
            # 从 status 移除
            del status["nodes"][nid]
        graveyard["updated_at"] = now_str
        nodes_config["total_nodes"] = sum(len(c["nodes"]) for c in nodes_config["categories"].values())

    # 3. 处理 pending 节点：测速且校验通过才加入 nodes.json
    existing_ids = {n["id"] for c in nodes_config["categories"].values() for n in c["nodes"]}
    new_pending = []
    expired_count = 0
    for node in pending["nodes"]:
        nid = node["id"]
        result = result_map.get(nid)
        if result and result["status"] == "online" and result.get("verified"):
            if nid in existing_ids:
                # 同 id 已在正式列表，不再重复写入覆盖状态
                continue
            # 加入正式列表
            cat = node.get("category", "universal_proxy")
            if cat not in nodes_config["categories"]:
                nodes_config["categories"][cat] = {"description": "", "nodes": []}
            node.pop("category", None)
            node.pop("added_at", None)
            nodes_config["categories"][cat]["nodes"].append(node)
            existing_ids.add(nid)
            status["nodes"][nid] = {
                "status": "online",
                "verified": True,
                "verified_at": now_str,
                "latency_ms": result["latency_ms"],
                "avg_latency_ms": result["latency_ms"],
                "bandwidth_mbps": result.get("bandwidth_mbps"),
                "capabilities": result.get("capabilities") or [],
                "consecutive_failures": 0,
                "content_failures": 0,
                "last_check": now_str,
                "first_failed_at": None,
                "history": [result["latency_ms"]],
                "failure_reasons": {},
                "range_ok": result.get("range_ok"),
                "range_error": result.get("range_error"),
                "release_range_ok": result.get("release_range_ok"),
                "release_range_error": result.get("release_range_error"),
            }
            record_check(status["nodes"][nid], result)
            changes.append({"id": nid, "type": "new_node", "category": cat, "latency": result["latency_ms"]})
        else:
            # 超期未通过就归档，否则 pending 只进不出，每轮都要重测全部存量
            added_at = node.get("added_at")
            try:
                age_days = (now - datetime.strptime(added_at, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)).days
            except (TypeError, ValueError):
                age_days = 0
            if age_days >= PENDING_TTL_DAYS:
                graveyard_put({
                    **node,
                    "removed_at": now_str,
                    "reason": f"待验证超期 {age_days} 天未通过内容校验",
                })
                expired_count += 1
            else:
                new_pending.append(node)
    pending["nodes"] = new_pending
    if expired_count:
        graveyard["updated_at"] = now_str
    pending["updated_at"] = now_str
    nodes_config["total_nodes"] = sum(len(c["nodes"]) for c in nodes_config["categories"].values())

    # 4. 按延迟排序 status（生成排序后的列表）
    sorted_online = sorted(
        [(nid, e) for nid, e in status["nodes"].items()
         if e["status"] == "online" and e.get("verified") and e.get("avg_latency_ms")],
        key=lambda x: x[1]["avg_latency_ms"]
    )
    status["sorted_by_latency"] = [nid for nid, _ in sorted_online]

    # 5. 更新 summary
    all_statuses = [e["status"] for e in status["nodes"].values()]
    status["summary"] = {
        "total": len(status["nodes"]),
        "online": all_statuses.count("online"),
        "verified": sum(1 for e in status["nodes"].values() if e["status"] == "online" and e.get("verified")),
        # online 含 web_mirror 这类只能测可达、无法做内容校验的节点；这个差值给下游识别用
        "unverified_online": sum(1 for e in status["nodes"].values()
                                 if e["status"] == "online" and not e.get("verified")),
        "unstable": all_statuses.count("unstable"),
        "offline": all_statuses.count("offline"),
        "dead": all_statuses.count("dead"),
        "unverified": all_statuses.count("unverified")
    }
    status["checked_at"] = now_str
    nodes_config["updated_at"] = now_str

    # 6. 保存所有文件
    save_published_json(NODES_FILE, nodes_config, "nodes.json")
    save_published_json(STATUS_FILE, status, "status.json")
    save_published_json(PENDING_FILE, pending, "pending.json")
    save_published_json(GRAVEYARD_FILE, graveyard, "graveyard.json")
    save_published_json(CHANGES_FILE, {"generated_at": now_str, "changes": changes}, "changes.json")

    # 7. 输出报告
    print(f"状态更新完成：{now_str}")
    print(f"  总计: {status['summary']['total']}")
    print(f"  ✅ 在线: {status['summary']['online']}")
    print(f"  ⚠️ 不稳定: {status['summary']['unstable']}")
    print(f"  ❌ 未验证: {status['summary']['unverified']}")
    if expired_count:
        print(f"  🗄️  待验证超期归档: {expired_count} 个（{PENDING_TTL_DAYS} 天未通过）")
    print(f"  ⚰️ 本轮退役: {len(dead_nodes)} 个，graveyard 累计 {len(graveyard['nodes'])} 条")
    if changes:
        print(f"\n状态变化 ({len(changes)} 项):")
        for c in changes:
            print(f"  - [{c['type']}] {c['id']}: {c.get('from','?')} → {c.get('to','?')}")
    else:
        print("\n无状态变化")


if __name__ == "__main__":
    main()
