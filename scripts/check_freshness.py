#!/usr/bin/env python3
"""巡检陈旧检查

巡检靠 GitHub schedule 触发，平台高峰期会延迟数小时、个别触发直接丢弃。
这种情况没有 run 可以失败，health-check 里的 failure 告警不会响，数据静默停更。
本脚本读 status.json 的 checked_at，超过阈值就推送飞书并以非 0 退出；
带 --dispatch 时会先看最近两小时内有没有巡检在跑，没有就调 API 手动触发一次，能自愈。

阈值默认 14 小时：实测 schedule 平均 12.8 小时一轮，按 8 小时判会频繁误报，
按 24 小时又太晚。要改就调这里一处。

用法: python3 scripts/check_freshness.py [--max-age-hours 14] [--no-notify]
      [--now ISO8601] [--dispatch --repo owner/repo]
退出码: 0 新鲜 / 2 已陈旧 / 1 读取或解析失败
"""
import argparse
import os
import sys
from datetime import datetime, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from jsonio import load_json  # noqa: E402
from layout import data_path  # noqa: E402
from notify_feishu import send_feishu  # noqa: E402

STATUS_FILE = data_path("status.json")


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


def _api(url, token, method="GET", payload=None):
    import json
    import urllib.request
    data = json.dumps(payload).encode() if payload else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", f"Bearer {token}")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            body = resp.read().decode()
            return True, (json.loads(body) if body else {})
    except Exception as e:
        return False, str(e)


def recent_run_exists(repo, token, hours=2):
    """最近有没有巡检在跑/刚跑完，避免重复 dispatch"""
    ok, data = _api(
        f"https://api.github.com/repos/{repo}/actions/workflows/health-check.yml/runs?per_page=1",
        token)
    if not ok:
        print(f"  查询最近运行失败: {data}")
        return True      # 查不到就别乱触发，交给下一轮
    runs = (data or {}).get("workflow_runs") or []
    if not runs:
        return False
    t = parse_time(runs[0].get("created_at") or "")
    if t is None:
        return True
    age = (datetime.now(timezone.utc) - t).total_seconds() / 3600
    return age < hours


def dispatch_health_check(repo, token):
    ok, resp = _api(
        f"https://api.github.com/repos/{repo}/actions/workflows/health-check.yml/dispatches",
        token, method="POST", payload={"ref": "main"})
    if ok:
        print(f"  ✅ 已触发巡检: {repo}")
    else:
        print(f"  ⚠️ 触发失败: {resp}")
    return ok


def check(checked_at, now, max_age_hours):
    """返回 (是否陈旧, 已过小时数)；时间解析不了按陈旧处理"""
    t = parse_time(checked_at)
    if t is None:
        return True, None
    age = (now - t).total_seconds() / 3600
    return age > max_age_hours, age


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--max-age-hours", type=float, default=14,
                    help="超过这么多小时没更新就算陈旧（默认 14，实测 schedule 平均 12.8 小时一轮）")
    ap.add_argument("--no-notify", action="store_true", help="只判定不推送")
    ap.add_argument("--now", default="", help="指定当前时间，测试用")
    ap.add_argument("--dispatch", action="store_true", help="陈旧时手动触发一轮巡检")
    ap.add_argument("--repo", default="", help="配合 --dispatch，owner/repo")
    args = ap.parse_args()

    status = load_json(STATUS_FILE, {})
    checked_at = status.get("checked_at")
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
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    if args.dispatch and args.repo and token:
        if recent_run_exists(args.repo, token):
            print("  最近两小时已有巡检运行，跳过触发")
        else:
            dispatch_health_check(args.repo, token)

    if not args.no_notify:
        send_feishu("[MirrorHub] 巡检停更", [
            detail,
            "定时任务可能被平台延迟或丢弃，去 Actions 手动 workflow_dispatch 跑一轮确认",
            "https://github.com/mihsian77/MirrorHub/actions/workflows/health-check.yml",
        ])
    return 2


if __name__ == "__main__":
    sys.exit(main())
