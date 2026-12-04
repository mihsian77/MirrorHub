"""check_freshness：陈旧判定边界

巡检断流时没有 run 失败，failure 告警不响；这里保证「没更新」本身能被判出来。
"""
from datetime import datetime, timedelta, timezone

import pytest

import check_freshness as cf

NOW = datetime(2026, 12, 4, 3, 0, tzinfo=timezone.utc)


def _ts(hours_ago):
    return (NOW - timedelta(hours=hours_ago)).strftime("%Y-%m-%dT%H:%M:%SZ")


def test_fresh_boundary():
    # 刚过 7 小时：不算陈旧
    stale, age = cf.check(_ts(7), NOW, 8)
    assert stale is False
    assert age == pytest.approx(7, abs=0.01)


def test_just_over_threshold():
    stale, age = cf.check(_ts(8.1), NOW, 8)
    assert stale is True
    assert age == pytest.approx(8.1, abs=0.01)


def test_long_outage():
    # 巡检真出现过的 20 小时空档
    stale, age = cf.check(_ts(20), NOW, 8)
    assert stale is True
    assert age == pytest.approx(20, abs=0.01)


def test_parse_offset_timezone():
    # +08:00 写法也要等价
    local = (NOW - timedelta(hours=9)).astimezone(timezone(timedelta(hours=8)))
    stale, age = cf.check(local.isoformat(), NOW, 8)
    assert stale is True
    assert age == pytest.approx(9, abs=0.01)


@pytest.mark.parametrize("bad", ["", None, "未知", "2026-13-40T25:61:00Z"])
def test_unparsable_counts_as_stale(bad):
    # 解析不了 = 不知道该不该信，按陈旧处理，不能静默放过
    stale, age = cf.check(bad, NOW, 8)
    assert stale is True
    assert age is None


def test_future_timestamp_not_stale():
    # 时钟漂移导致的「未来时间」不该报陈旧，否则页面会误报
    stale, _ = cf.check(_ts(-2), NOW, 8)
    assert stale is False
