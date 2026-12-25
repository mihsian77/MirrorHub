"""白名单候选报告：只读筛选 online + verified + range_ok。"""
import report_allowlist_candidates as report


def _node(nid, url, cat="universal_proxy"):
    return {"id": nid, "name": nid, "url": url, "supports": ["raw"]}


def _nodes():
    return {"categories": {"universal_proxy": {"nodes": [
        _node("in", "https://gh.old.example"),
        _node("bad-range", "https://bad.new.example"),
        _node("no-range", "https://old.new.example"),
        _node("blocked", "https://blocked.new.example"),
        _node("ok", "https://gh.new.example"),
    ]}}}


def _status():
    def e(status="online", verified=True, range_ok=True, lat=100):
        return {"status": status, "verified": verified, "range_ok": range_ok,
                "latency_ms": lat, "bandwidth_mbps": 1.5, "capabilities": ["raw"]}
    return {"nodes": {
        "in": e(),
        "bad-range": e(range_ok=False),
        "no-range": e(range_ok=None, lat=50),
        "blocked": e(),
        "ok": e(lat=120),
    }}


def test_collect_candidates_filters_allowlist_and_range():
    got, unknown = report.collect_candidates(
        _nodes(), _status(), {"old.example"}, {"blocked.new.example"}
    )
    assert [c["id"] for c in got] == ["ok"]
    assert got[0]["apex"] == "new.example"
    assert unknown == 1


def test_collect_candidates_uses_apex_for_eu_org():
    nodes = {"categories": {"universal_proxy": {"nodes": [_node("eu", "https://gh.noki.eu.org")]}}}
    status = {"nodes": {"eu": {"status": "online", "verified": True, "range_ok": True, "latency_ms": 10}}}
    got, _ = report.collect_candidates(nodes, status, set(), set())
    assert got[0]["apex"] == "noki.eu.org"
    got, _ = report.collect_candidates(nodes, status, {"noki.eu.org"}, set())
    assert got == []
