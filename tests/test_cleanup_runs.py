"""cleanup 保留策略：按 workflow 分组，别让 Tests/Pages 挤掉巡检历史

线上实际情况：Health Check 只剩 6 条可查，其余名额被 Tests 和 Pages 的运行占满。
"""
import cleanup_workflow_runs as cw

CUR = 9999


def _run(rid, wf_id, name, status="completed", wf_name=None):
    return {"id": rid, "workflow_id": wf_id, "name": wf_name or name, "status": status}


def test_single_workflow_keeps_n():
    runs = [_run(100 - i, 1, "Health Check") for i in range(25)]
    to_delete, kept, stats = cw.plan_deletions(runs, 10, CUR)
    assert len(to_delete) == 15
    assert kept == 10
    assert stats["Health Check"] == (10, 15)


def test_grouping_stops_cross_workflow_stealing():
    # 旧实现按全局 20 条截断：Tests 一多，巡检 20 条全被挤掉
    runs = []
    for i in range(15):
        runs.append(_run(700 - i, 3, "Tests"))
    for i in range(15):
        runs.append(_run(300 - i, 1, "Health Check"))
    to_delete, kept, stats = cw.plan_deletions(runs, 10, CUR)
    assert stats["Tests"] == (10, 5)
    assert stats["Health Check"] == (10, 5)
    assert len(to_delete) == 10


def test_current_run_always_kept_even_at_tail():
    # 本次 run 排在组尾部时不能被删
    runs = [_run(CUR, 1, "Health Check")] + [_run(100 - i, 1, "Health Check") for i in range(15)]
    to_delete, kept, _ = cw.plan_deletions(runs, 10, CUR)
    assert CUR not in to_delete
    assert kept == 10          # 本次占一个名额，历史只留 9 条
    assert len(to_delete) == 6


def test_unfinished_runs_never_deleted():
    runs = ([_run(500 - i, 1, "Health Check") for i in range(10)]
            + [_run(480, 1, "Health Check", status="in_progress"),
               _run(479, 1, "Health Check", status="queued")]
            + [_run(100, 1, "Health Check"), _run(99, 1, "Health Check")])
    to_delete, kept, _ = cw.plan_deletions(runs, 10, CUR)
    assert 480 not in to_delete and 479 not in to_delete
    assert kept == 12          # 10 + 2 未完成


def test_under_limit_deletes_nothing():
    runs = [_run(10 - i, 1, "Pages") for i in range(4)]
    to_delete, kept, _ = cw.plan_deletions(runs, 10, CUR)
    assert to_delete == []
    assert kept == 4


def test_workflow_rename_stays_one_group():
    # workflow 改名后 id 不变，历史不该被当成新组重新计数
    runs = ([_run(300 - i, 7, "Health Check") for i in range(6)]
            + [_run(280 - i, 7, "Health Check（改名后）") for i in range(6)])
    to_delete, kept, stats = cw.plan_deletions(runs, 8, CUR)
    assert kept == 8
    assert len(to_delete) == 4


def test_empty_list():
    to_delete, kept, stats = cw.plan_deletions([], 10, CUR)
    assert to_delete == [] and kept == 0 and stats == {}
