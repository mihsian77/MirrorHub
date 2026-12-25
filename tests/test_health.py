"""节点体检字段：累计口径与对外清单输出。"""
import json

import health


def test_record_check_accumulates_and_keeps_evidence_on_failure():
    entry = {
        "verified_at": "2026-12-20T00:00:00Z",
        "last_verified_url": "https://gp.example.com/old",
        "last_verified_http_status": 200,
    }
    health.record_check(entry, {
        "status": "online", "verified": True, "http_status": 206,
        "succeeded_url": "https://gp.example.com/raw/README",
    })
    assert entry["checks_total"] == 1
    assert entry["checks_passed"] == 1
    assert entry["failure_reasons"] == {}
    assert entry["last_verified_url"] == "https://gp.example.com/raw/README"
    assert entry["last_verified_http_status"] == 206

    health.record_check(entry, {"status": "offline", "verified": False, "fail_reason": "net_error"})
    assert entry["checks_total"] == 2
    assert entry["checks_passed"] == 1
    assert entry["failure_reasons"] == {"net_error": 1}
    assert entry["last_verified_url"] == "https://gp.example.com/raw/README"

    fields = health.public_health_fields(entry)
    assert fields["last_verified_at"] == "2026-12-20T00:00:00Z"
    assert fields["success_rate"] == 0.5
    assert fields["checks_total"] == 2
    assert fields["failure_reasons"] == {"net_error": 1}
    assert fields["verification_evidence"] == {
        "url": "https://gp.example.com/raw/README",
        "http_status": 206,
        "content_matched": True,
        "checked_at": "2026-12-20T00:00:00Z",
    }


def test_record_check_failure_reason_fallbacks():
    entry = {}
    health.record_check(entry, {"status": "online", "verified": False})
    health.record_check(entry, None)
    assert entry["checks_total"] == 2
    assert entry["checks_passed"] == 0
    assert entry["failure_reasons"] == {"content_unverified": 1, "no_result": 1}
    assert health.success_rate(entry) == 0.0
    assert health.verification_evidence(entry) is None


def _write(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")


def test_generators_export_health_fields(tmp_path, monkeypatch):
    import generate_active_nodes
    import generate_mirrors

    nodes = {
        "categories": {"universal_proxy": {"default_url_template": "{node_url}/{github_url}", "nodes": [
            {"id": "gp", "name": "GP", "url": "https://gp.example.com"}]}},
        "total_nodes": 1,
    }
    status = {
        "checked_at": "2026-12-21T11:40:00Z",
        "nodes": {"gp": {
            "status": "online", "verified": True, "verified_at": "2026-12-21T11:40:00Z",
            "latency_ms": 100, "avg_latency_ms": 100, "bandwidth_mbps": 1.5,
            "capabilities": ["raw"], "checks_total": 4, "checks_passed": 3,
            "failure_reasons": {"net_error": 1},
            "last_verified_url": "https://gp.example.com/raw/README",
            "last_verified_http_status": 200,
        }},
    }
    _write(tmp_path / "nodes.json", nodes)
    _write(tmp_path / "status.json", status)

    monkeypatch.setattr(generate_active_nodes, "NODES_FILE", str(tmp_path / "nodes.json"))
    monkeypatch.setattr(generate_active_nodes, "STATUS_FILE", str(tmp_path / "status.json"))
    monkeypatch.setattr(generate_active_nodes, "OUTPUT_FILE", str(tmp_path / "active.json"))
    monkeypatch.setattr(generate_active_nodes, "load_allowed_apex", lambda: {"example.com"})
    monkeypatch.setattr(generate_active_nodes, "load_blocked_domains", lambda: set())
    generate_active_nodes.main()

    monkeypatch.setattr(generate_mirrors, "NODES_FILE", str(tmp_path / "nodes.json"))
    monkeypatch.setattr(generate_mirrors, "STATUS_FILE", str(tmp_path / "status.json"))
    monkeypatch.setattr(generate_mirrors, "OUTPUT_FILE", str(tmp_path / "mirrors.json"))
    monkeypatch.setattr(generate_mirrors, "load_allowed_apex", lambda: {"example.com"})
    monkeypatch.setattr(generate_mirrors, "load_blocked_domains", lambda: set())
    generate_mirrors.main()

    expected = {
        "last_verified_at": "2026-12-21T11:40:00Z",
        "verification_evidence": {
            "url": "https://gp.example.com/raw/README",
            "http_status": 200,
            "content_matched": True,
            "checked_at": "2026-12-21T11:40:00Z",
        },
        "success_rate": 0.75,
        "checks_total": 4,
        "failure_reasons": {"net_error": 1},
    }
    for name in ("active.json", "mirrors.json"):
        node = json.loads((tmp_path / name).read_text(encoding="utf-8"))["nodes"][0]
        for key, value in expected.items():
            assert node[key] == value, (name, key)


def test_public_health_fields_range_fields_optional():
    entry = {"range_ok": False, "range_error": "bad_content_range",
             "release_range_ok": True, "release_range_error": None}
    fields = health.public_health_fields(entry)
    assert fields["range_ok"] is False
    assert fields["range_error"] == "bad_content_range"
    assert fields["release_range_ok"] is True
    assert "release_range_error" not in fields
    legacy = health.public_health_fields({})
    assert "range_ok" not in legacy and "release_range_ok" not in legacy


def test_generators_filter_and_sort_range_fields(tmp_path, monkeypatch):
    import generate_active_nodes
    import generate_mirrors

    def node(nid, url):
        return {"id": nid, "name": nid, "url": url}

    nodes = {
        "categories": {"universal_proxy": {"default_url_template": "{node_url}/{github_url}", "nodes": [
            node("good-fast", "https://good-fast.example.com"),
            node("good-slow", "https://good-slow.example.com"),
            node("unknown-fast", "https://unknown-fast.example.com"),
            node("bad-fast", "https://bad-fast.example.com"),
        ]}},
        "total_nodes": 4,
    }

    def entry(lat, range_ok=None, error=None):
        e = {"status": "online", "verified": True, "verified_at": "2026-12-21T11:40:00Z",
             "latency_ms": lat, "avg_latency_ms": lat, "bandwidth_mbps": 1.0,
             "capabilities": ["raw"], "checks_total": 1, "checks_passed": 1, "failure_reasons": {}}
        if range_ok is not None:
            e["range_ok"] = range_ok
        if error is not None:
            e["range_error"] = error
        return e
    status = {"checked_at": "2026-12-21T11:40:00Z", "nodes": {
        "good-fast": entry(50, True), "good-slow": entry(200, True),
        "unknown-fast": entry(10), "bad-fast": entry(5, False, "bad_content_range"),
    }}
    _write(tmp_path / "nodes.json", nodes)
    _write(tmp_path / "status.json", status)
    monkeypatch.setattr(generate_active_nodes, "NODES_FILE", str(tmp_path / "nodes.json"))
    monkeypatch.setattr(generate_active_nodes, "STATUS_FILE", str(tmp_path / "status.json"))
    monkeypatch.setattr(generate_active_nodes, "OUTPUT_FILE", str(tmp_path / "active.json"))
    monkeypatch.setattr(generate_active_nodes, "load_allowed_apex", lambda: {"example.com"})
    monkeypatch.setattr(generate_active_nodes, "load_blocked_domains", lambda: set())
    generate_active_nodes.main()
    active = json.loads((tmp_path / "active.json").read_text(encoding="utf-8"))
    assert [n["id"] for n in active["nodes"]] == ["good-fast", "good-slow", "unknown-fast"]
    assert active["total_online"] == 3
    assert all(n["apex"] == "example.com" for n in active["nodes"])

    monkeypatch.setattr(generate_mirrors, "NODES_FILE", str(tmp_path / "nodes.json"))
    monkeypatch.setattr(generate_mirrors, "STATUS_FILE", str(tmp_path / "status.json"))
    monkeypatch.setattr(generate_mirrors, "OUTPUT_FILE", str(tmp_path / "mirrors.json"))
    monkeypatch.setattr(generate_mirrors, "load_allowed_apex", lambda: {"example.com"})
    monkeypatch.setattr(generate_mirrors, "load_blocked_domains", lambda: set())
    generate_mirrors.main()
    mirrors = json.loads((tmp_path / "mirrors.json").read_text(encoding="utf-8"))
    assert [n["id"] for n in mirrors["nodes"]] == ["good-fast", "good-slow", "unknown-fast", "bad-fast"]
    by_id = {n["id"]: n for n in mirrors["nodes"]}
    assert by_id["bad-fast"]["range_ok"] is False
    assert by_id["bad-fast"]["range_error"] == "bad_content_range"
    assert by_id["good-fast"]["apex"] == "example.com"
