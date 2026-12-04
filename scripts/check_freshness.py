#!/usr/bin/env python3
"""巡检陈旧检查

巡检靠 GitHub schedule 触发，平台高峰期会延迟数小时、个别触发直接丢弃。
这种情况没有 run 可以失败，health-check 里的 failure 告警不会响，数据静默停更。
本脚本独立读 status.json 的 checked_at，超过阈值就推送飞书并以非 0 退出，
让 workflow run 在列表里标红，同时群里能收到消息。

用法: python3 scripts/check_freshness.py [--max-age-hours 8] [--no-notify] [--now ISO8601]
退出码: 0 新鲜 / 2 已陈旧 / 1 读取或解析失败
"""
import argparse
import os
import sys
from datetime import datetime, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from jsonio import load_json  # noqa: E402
from notify_feishu import send_feishu  # noqa: E402

STATUS_FILE = os.path.join(HERE, "..", "status.json")


def parse_time(s):
    """解析 ISO8601（带 Z 或 +08:00），失败返回 None"""
    if not s or not isinstance(s, str):
        return None
    t = s.strip().replace("Z", "+00:00")
    try:
        d = datetime.fromisoformat(t)
    except ValueError:
        return None
    return d if d.tzinfo else d.replace(tzinfo=timezone.utc)


def check(checked_at, now, max_age_hours):
    """返回 (是否陈旧, 已过小时数)；时间解析不了按陈旧处理"""
    t = parse_time(checked_at)
    if t is None:
        return True, None
    age = (now - t).total_seconds() / 3600
    return age > max_age_hours, age


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--max-age-hours", type=float, default=8,
                    help="超过这么多小时没更新就算陈旧（默认 8，巡检周期是 6）")
    ap.add_argument("--no-notify", action="store_true", help="只判定不推送")
    ap.add_argument("--now", default="", help="指定当前时间，测试用")
    args = ap.parse_args()

    status = load_json(STATUS_FILE, {})
    checked_at = status.get("checked_at") or status.get("updated_at")
    if not checked_at:
        print(f"[FAIL] {STATUS_FILE} 里没有 checked_at 字段")
        return 1

    now = parse_time(args.now) if args.now else datetime.now(timezone.utc)
    if now is None:
        print(f"[FAIL] --now 解析失败: {args.now}")
        return 1

    stale, age = check(checked_at, now, args.max_age_hours)
    if age is None:
        detail = f"最近一次巡检时间解析失败（{checked_at}）"
    else:
        detail = f"最近一次数据更新 {checked_at}，已过去 {age:.1f} 小时"

    if not stale:
        print(f"[OK] {detail}，阈值 {args.max_age_hours} 小时")
        return 0

    print(f"[STALE] {detail}，超过阈值 {args.max_age_hours} 小时")
    if not args.no_notify:
        send_feishu("[MirrorHub] 巡检停更", [
            detail,
            "定时任务可能被平台延迟或丢弃，去 Actions 手动 workflow_dispatch 跑一轮确认",
            "https://github.com/mihsian77/MirrorHub/actions/workflows/health-check.yml",
        ])
    return 2


if __name__ == "__main__":
    sys.exit(main())
