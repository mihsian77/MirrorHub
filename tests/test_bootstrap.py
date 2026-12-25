"""bootstrap 冷启动引导：只放能拼任意 URL 的通用代理，且按注册域分散"""
import generate_bootstrap as gb


def _node(nid, url, domain, tpl="{node_url}/{github_url}", caps=("raw",), cat="universal_proxy", lat=50, range_ok=None):
    n = {"id": nid, "url": url, "domain": domain, "category": cat,
         "capabilities": list(caps), "url_template": tpl, "latency_ms": lat}
    if range_ok is not None:
        n["range_ok"] = range_ok
    return n


def _status(id_hist):
    return {"checked_at": "2026-12-09T03:18:10Z",
            "nodes": {k: {"history": [1] * n} for k, n in id_hist.items()}}


def test_only_universal_proxy():
    mirrors = {"nodes": [_node("a", "https://a.com", "a.com"),
                         _node("cdn", "https://cdn.x.com", "x.com", cat="cdn_raw")]}
    picked = gb.select_nodes(mirrors, _status({"a": 5, "cdn": 5}))
    assert [n["id"] for n in picked] == ["a"]


def test_requires_raw_capability():
    mirrors = {"nodes": [_node("cloneonly", "https://b.com", "b.com", caps=("clone",)),
                         _node("ok", "https://c.com", "c.com")]}
    picked = gb.select_nodes(mirrors, _status({"cloneonly": 5, "ok": 5}))
    assert [n["id"] for n in picked] == ["ok"]


def test_requires_github_url_placeholder():
    # jsDelivr 那种按仓库形状的模板拼不出任意下载地址
    mirrors = {"nodes": [_node("jsd", "https://cdn.jsdelivr.net", "jsdelivr.net",
                               tpl="https://{node_url}/gh/{owner}/{repo}@{ref}/{path}"),
                         _node("proxy", "https://d.com", "d.com")]}
    picked = gb.select_nodes(mirrors, _status({"jsd": 5, "proxy": 5}))
    assert [n["id"] for n in picked] == ["proxy"]


def test_history_threshold_filters_new_nodes():
    mirrors = {"nodes": [_node("new", "https://e.com", "e.com", lat=10),
                         _node("old", "https://f.com", "f.com", lat=200)]}
    picked = gb.select_nodes(mirrors, _status({"new": 1, "old": 6}))
    assert [n["id"] for n in picked] == ["old"]


def test_falls_back_when_all_nodes_are_new():
    # 全都没跑够轮次时不能交空文件，冷启动还要靠它
    mirrors = {"nodes": [_node("n1", "https://g.com", "g.com", lat=20),
                         _node("n2", "https://h.com", "h.com", lat=30)]}
    picked = gb.select_nodes(mirrors, _status({"n1": 1, "n2": 0}))
    assert len(picked) == 2


def test_spread_by_apex_across_limit():
    # 6 条同注册域 + 2 条异域，8 个名额不能全给同一个域
    nodes = [_node(f"same{i}", f"https://v{i}.gh-proxy.org", "gh-proxy.org", lat=10 + i) for i in range(6)]
    nodes += [_node("other", "https://other.com", "other.com", lat=90),
              _node("other2", "https://other2.net", "other2.net", lat=95)]
    hist = {n["id"]: 4 for n in nodes}
    picked = gb.select_nodes({"nodes": nodes}, _status(hist), max_nodes=3)
    apexes = {n["domain"] for n in picked}
    assert len(apexes) == 3, "同一注册域不应占满全部名额"


def test_empty_input_does_not_crash():
    payload = gb.build_payload({"nodes": []}, {"nodes": {}, "checked_at": "未知"})
    assert payload["count"] == 0
    assert payload["nodes"] == []
    assert payload["fetch_path"].endswith("mirrors.json")


def test_payload_keeps_attribution_and_time():
    mirrors = {"nodes": [_node("a", "https://a.com", "a.com")]}
    payload = gb.build_payload(mirrors, _status({"a": 5}))
    assert payload["attribution_required"] is True
    assert payload["updated_at"] == "2026-12-09T03:18:10Z"
    assert payload["schema_version"] == "1"


def test_tld_quota_limits_same_suffix_cluster():
    # 12 条 .xyz（不同注册域、不同 apex）不能占满 8 个名额
    nodes = [_node(f"xyz{i}", f"https://h{i}.{1000+i}.xyz", f"{1000+i}.xyz", lat=10 + i)
             for i in range(12)]
    nodes += [_node("c1", "https://a.com", "a.com", lat=200),
              _node("o1", "https://b.org", "b.org", lat=210),
              _node("t1", "https://c.top", "c.top", lat=220)]
    hist = {n["id"]: 4 for n in nodes}
    picked = gb.select_nodes({"nodes": nodes}, _status(hist), max_nodes=8)
    tlds = [n["domain"].rsplit(".", 1)[-1] for n in picked]
    assert tlds.count("xyz") <= gb.MAX_PER_TLD
    assert len(picked) == 5      # 12 条 xyz 只取 2 条，再补 3 条其他 TLD


def test_skips_broken_range_and_prefers_working_range():
    mirrors = {"nodes": [
        _node("broken", "https://bad.com", "bad.com", lat=1, range_ok=False),
        _node("unknown", "https://u.com", "u.com", lat=5),
        _node("working", "https://good.com", "good.com", lat=100, range_ok=True),
    ]}
    hist = {"broken": 5, "unknown": 5, "working": 5}
    picked = gb.select_nodes(mirrors, _status(hist))
    assert [n["id"] for n in picked] == ["working", "unknown"]
    # 全部缺 enough history 时也不能把伪 Range 节点拿回来兜底
    fallback = gb.select_nodes(mirrors, _status({"broken": 5, "unknown": 1, "working": 1}))
    assert [n["id"] for n in fallback] == ["working", "unknown"]
