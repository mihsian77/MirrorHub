#!/usr/bin/env python3
"""节点体检字段的统一口径。

status.json 累计每轮巡检结果，对外清单（active-nodes.json / mirrors.json）输出摘要。
字段是 schema_version=1 的兼容追加：下游可忽略，不要求立即消费。
"""




def record_check(entry, result):
    """把本轮巡检结果记到 status 节点记录上（原地修改）。"""
    entry["checks_total"] = int(entry.get("checks_total") or 0) + 1
    entry["checks_passed"] = int(entry.get("checks_passed") or 0)
    entry["failure_reasons"] = dict(entry.get("failure_reasons") or {})

    passed = bool(result and result.get("status") == "online" and result.get("verified"))
    if passed:
        entry["checks_passed"] += 1
        url = result.get("succeeded_url") or result.get("test_url")
        if url:
            entry["last_verified_url"] = url
            entry["last_verified_http_status"] = result.get("http_status")
        return

    if not result:
        reason = "no_result"
    elif result.get("status") == "online" and not result.get("verified"):
        reason = result.get("fail_reason") or "content_unverified"
    else:
        reason = result.get("fail_reason") or "unknown"

    entry["failure_reasons"][reason] = entry["failure_reasons"].get(reason, 0) + 1


def success_rate(entry):
    """内容校验累计成功率，0~1；没有检查样本时返回 None。"""
    total = int(entry.get("checks_total") or 0)
    if total <= 0:
        return None
    passed = int(entry.get("checks_passed") or 0)
    return round(passed / total, 4)


def verification_evidence(entry):
    """最近一次通过内容校验的证据摘要；从未通过过则为 None。"""
    url = entry.get("last_verified_url")
    if not url or not entry.get("verified_at"):
        return None
    return {
        "url": url,
        "http_status": entry.get("last_verified_http_status"),
        "content_matched": True,
        "checked_at": entry.get("verified_at"),
    }


def public_health_fields(entry):
    """给 active-nodes.json / mirrors.json 的节点体检字段。"""
    fields = {
        "last_verified_at": entry.get("verified_at"),
        "verification_evidence": verification_evidence(entry),
        "success_rate": success_rate(entry),
        "checks_total": int(entry.get("checks_total") or 0),
        "failure_reasons": dict(entry.get("failure_reasons") or {}),
    }
    # 分段（Range）能力是兼容追加字段：有结论才输出，旧数据缺字段时下游按未知处理。
    for key in ("range_ok", "release_range_ok"):
        if isinstance(entry.get(key), bool):
            fields[key] = entry[key]
    for key in ("range_error", "release_range_error"):
        if entry.get(key):
            fields[key] = entry[key]
    return fields
