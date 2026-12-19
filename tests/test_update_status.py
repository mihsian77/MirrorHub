import json
from datetime import datetime, timedelta, timezone

import update_status


def _setup(tmp_path, monkeypatch, *, results, status, pending, graveyard):
    files = {
        "NODES_FILE": {"categories": {"universal_proxy": {"description": "", "nodes": [
            {"id": "gp", "name": "GP", "url": "https://gp.example.com", "supports": ["raw"]}]}},
            "total_nodes": 1},
        "STATUS_FILE": status,
        "PENDING_FILE": pending,
        "GRAVEYARD_FILE": graveyard,
        "TEST_RESULTS_FILE": {"results": results},
        "CHANGES_FILE": [],
    }
    for name, payload in files.items():
        path = tmp_path / f"{name}.json"
        path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
        monkeypatch.setattr(update_status, name, str(path))
    update_status.main()


def _load(tmp_path, name):
    return json.loads((tmp_path / f"{name}.json").read_text(encoding="utf-8"))


def test_verified_cleared_on_failure(tmp_path, monkeypatch):
    status = {"nodes": {"gp": {
        "status": "online", "verified": True, "verified_at": "2026-11-30T00:00:00Z",
        "latency_ms": 100, "history": [100], "consecutive_failures": 0, "content_failures": 0,
        "last_check": "2026-11-30T00:00:00Z", "first_failed_at": None}},
        "summary": {}}
    results = [{"id": "gp", "status": "offline", "verified": False, "fail_reason": "net_error"}]
    _setup(tmp_path, monkeypatch, results=results, status=status,
           pending={"nodes": []}, graveyard={"nodes": []})

    entry = _load(tmp_path, "STATUS_FILE")["nodes"]["gp"]
    assert entry["status"] == "unstable"
    assert entry["verified"] is False
    assert entry["verified_at"] == "2026-11-30T00:00:00Z"


def test_pending_ttl_archived_and_kept(tmp_path, monkeypatch):
    now = datetime.now(timezone.utc)
    pending = {"nodes": [
        {"id": "old", "url": "https://old.example.xyz",
         "added_at": (now - timedelta(days=30)).strftime("%Y-%m-%dT%H:%M:%SZ"), "supports": ["raw"]},
        {"id": "fresh", "url": "https://fresh.example.xyz",
         "added_at": (now - timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%SZ"), "supports": ["raw"]}]}
    status = {"nodes": {}, "summary": {}}
    _setup(tmp_path, monkeypatch, results=[], status=status,
           pending=pending, graveyard={"nodes": []})

    assert [n["id"] for n in _load(tmp_path, "PENDING_FILE")["nodes"]] == ["fresh"]
    grave = _load(tmp_path, "GRAVEYARD_FILE")["nodes"]
    assert [g["id"] for g in grave] == ["old"]
    assert "待验证超期" in grave[0]["reason"]


def test_graveyard_dedupes_by_id(tmp_path, monkeypatch):
    graveyard = {"nodes": [
        {"id": "dup", "url": "https://dup.example.com", "removed_at": "2026-10-06T00:00:00Z"},
        {"id": "dup", "url": "https://dup.example.com", "removed_at": "2026-11-20T00:00:00Z"}]}
    _setup(tmp_path, monkeypatch, results=[], status={"nodes": {}, "summary": {}},
           pending={"nodes": []}, graveyard=graveyard)

    grave = _load(tmp_path, "GRAVEYARD_FILE")["nodes"]
    assert len([g for g in grave if g["id"] == "dup"]) == 1
    assert grave[0]["removed_at"] == "2026-11-20T00:00:00Z"


def test_new_node_first_failure_stays_unverified(tmp_path, monkeypatch):
    results = [{"id": "gp", "status": "offline", "verified": False, "fail_reason": "net_error"}]
    _setup(tmp_path, monkeypatch, results=results, status={"nodes": {}, "summary": {}},
           pending={"nodes": []}, graveyard={"nodes": []})

    data = _load(tmp_path, "STATUS_FILE")
    assert data["nodes"]["gp"]["status"] == "unverified"
    assert data["summary"]["unverified"] == 1
