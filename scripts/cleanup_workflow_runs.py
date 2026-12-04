#!/usr/bin/env python3
"""清理旧的 GitHub Actions 工作流运行记录

保留粒度按 workflow 分开。原来的写法是"所有 workflow 合计保留最近 20 条"，
Tests / Pages 跑得多，几轮就把 Health Check 的运行挤没了，想回溯哪一轮没跑时
翻不出记录。

用法:
  python3 cleanup_workflow_runs.py <repo> <token> <current_run_id> \
      [--keep-per-workflow 10] [--max-pages 3] [--dry-run]

退出码: 0 正常 / 1 参数错误
"""
import sys
import time
import urllib.error
import urllib.request
import json

DEFAULT_KEEP_PER_WORKFLOW = 10
DEFAULT_MAX_PAGES = 3     # 每页 100 条，最多扫这么多页，别把 API 额度花在清理上
MAX_DELETE_FAILURES = 5   # 连续删失败就停，多半是权限或限流


def api_request(url, token, method="GET"):
    req = urllib.request.Request(url, method=method)
    req.add_header("Authorization", f"token {token}")
    req.add_header("Accept", "application/vnd.github+json")
    try:
        with urllib.request.urlopen(req) as resp:
            if resp.status == 204:
                return True, {}
            return True, json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        body = ""
        try:
            body = e.read().decode()[:120]
        except Exception:
            pass
        print(f"  API 错误 {e.code}: {body}")
        return False, {}
    except Exception as e:
        print(f"  请求失败: {e}")
        return False, {}


def plan_deletions(runs, keep_per_workflow, current_run_id):
    """按 workflow 分组，每组保留最近 keep_per_workflow 条

    runs 需按 created_at 倒序传入（API 就是这个顺序）。
    当前 run 和未完成（queued / in_progress）的 run 一律计入保留名额、不删。
    返回 (要删的 id 列表, 保留数, {workflow 显示名: (保留, 删除)})。
    """
    groups = {}
    for r in runs:
        key = r.get("workflow_id") or r.get("name") or "unknown"
        groups.setdefault(key, []).append(r)

    to_delete = []
    kept_total = 0
    stats = {}
    for key, rs in groups.items():
        label = rs[0].get("name") or str(key)
        kept = 0
        for r in rs:
            if r.get("id") == current_run_id:
                kept += 1
                continue
            if r.get("status") != "completed":
                kept += 1      # 正在跑的不碰，删了没意义还容易报错
                continue
            if kept < keep_per_workflow:
                kept += 1
                continue
            to_delete.append(r["id"])
        kept_total += kept
        stats[label] = (kept, len(rs) - kept)
    return to_delete, kept_total, stats


def fetch_runs(repo, token, max_pages):
    """按页拉取 run 列表，保持时间倒序"""
    runs, seen = [], set()
    for page in range(1, max_pages + 1):
        url = f"https://api.github.com/repos/{repo}/actions/runs?per_page=100&page={page}"
        ok, data = api_request(url, token)
        if not ok:
            break
        batch = data.get("workflow_runs", [])
        if not batch:
            break
        for r in batch:
            if r["id"] not in seen:
                seen.add(r["id"])
                runs.append(r)
        if len(batch) < 100:
            break
        time.sleep(0.3)     # 翻页之间让一下，别触发二级限流
    return runs


def parse_args(argv):
    if len(argv) < 4:
        return None
    repo, token, current_run_id = argv[1], argv[2], int(argv[3])
    keep_per_workflow = DEFAULT_KEEP_PER_WORKFLOW
    max_pages = DEFAULT_MAX_PAGES
    dry_run = "--dry-run" in argv
    rest = argv[4:]
    for i, a in enumerate(rest):
        if a == "--keep-per-workflow" and i + 1 < len(rest):
            keep_per_workflow = int(rest[i + 1])
        if a == "--max-pages" and i + 1 < len(rest):
            max_pages = int(rest[i + 1])
    return repo, token, current_run_id, keep_per_workflow, max_pages, dry_run


def main():
    parsed = parse_args(sys.argv)
    if not parsed:
        print(__doc__)
        return 1
    repo, token, current_run_id, keep_per_workflow, max_pages, dry_run = parsed

    print(f"仓库: {repo}")
    print(f"本次运行 ID: {current_run_id}")
    print(f"每个 workflow 保留 {keep_per_workflow} 条，最多扫 {max_pages} 页"
          + ("（dry-run，不真删）" if dry_run else ""))

    runs = fetch_runs(repo, token, max_pages)
    print(f"拿到运行记录 {len(runs)} 条")

    to_delete, kept_total, stats = plan_deletions(runs, keep_per_workflow, current_run_id)
    for label, (kept, removed) in sorted(stats.items()):
        print(f"  {label}: 保留 {kept}，待删 {removed}")

    if dry_run:
        print(f"[dry-run] 计划删除 {len(to_delete)} 条，实际未动")
        return 0

    deleted, failures = 0, 0
    for rid in to_delete:
        ok, _ = api_request(
            f"https://api.github.com/repos/{repo}/actions/runs/{rid}",
            token, method="DELETE")
        if ok:
            deleted += 1
        else:
            failures += 1
            if failures >= MAX_DELETE_FAILURES:
                print(f"  连续失败 {failures} 次，停止删除（多为权限或限流）")
                break

    print(f"\n清理完成: 删除 {deleted} 条，保留 {kept_total} 条"
          + (f"，失败 {failures} 条" if failures else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
