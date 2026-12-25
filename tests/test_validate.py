import json
import os
import shutil

import pytest

import validate

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _write(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")


def _setup(tmp_path, monkeypatch, status_entry, extra_category=None, active_node=None):
    docs = tmp_path / "docs"
    docs.mkdir()
    shutil.copy(os.path.join(REPO_ROOT, "docs", "integration.md"), docs / "integration.md")

    nodes = {"categories": {"universal_proxy": {"default_url_template": "{node_url}/{github_url}", "nodes": [
        {"id": "gp", "name": "GP", "url": "https://gp.example.com", "supports": ["raw"]}]}},
        "total_nodes": 1}
    if extra_category:
        nodes["categories"].update(extra_category)
    _write(tmp_path / "NODES_FILE.json", nodes)
    _write(tmp_path / "SOURCES_FILE.json", {"sources": []})
    base_active = {"id": "gp", "verified": True, "domain": "gp.example.com", "apex": "example.com", "category": "universal_proxy"}
    active = [active_node or base_active]
    statuses = {"gp": status_entry}
    for n in active:
        if n["id"] != "gp":
            statuses[n["id"]] = {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"}
    _write(tmp_path / "PENDING_FILE.json", {"nodes": []})
    _write(tmp_path / "STATUS_FILE.json", {"nodes": statuses})
    _write(tmp_path / "GRAVEYARD_FILE.json", {"nodes": []})
    _write(tmp_path / "ACTIVE_FILE.json", {"schema_version": "1", "total_online": len(active),
                                          "distinct_domains": len({n["apex"] for n in active}),
                                          "nodes": active})
    mirror_nodes = [{"id": n["id"], "capabilities": n.get("capabilities", ["raw"])} for n in active]
    _write(tmp_path / "MIRRORS_FILE.json", {"schema_version": "1", "count": len(mirror_nodes),
                                            "attribution_required": True,
                                            "attribution_text": "节点由 MirrorHub 提供",
                                            "contract": {"raw": "x"}, "nodes": mirror_nodes})

    for name in ("NODES_FILE", "SOURCES_FILE", "PENDING_FILE", "STATUS_FILE",
                 "GRAVEYARD_FILE", "ACTIVE_FILE", "MIRRORS_FILE"):
        monkeypatch.setattr(validate, name, str(tmp_path / f"{name}.json"))
    monkeypatch.setattr(validate, "INTEGRATION_DOC", str(docs / "integration.md"))


def test_consistent_repo_passes(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    validate.main()


def test_schema_version_mismatch_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    path = tmp_path / "ACTIVE_FILE.json"
    payload = json.loads(path.read_text(encoding="utf-8"))
    payload["schema_version"] = "2"
    _write(path, payload)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_stale_verified_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "unstable", "verified": True,
                                   "verified_at": "2026-12-01T00:00:00Z"})
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_cdn_raw_in_active_fails(tmp_path, monkeypatch):
    # jsDelivr 这类节点不吃 contract 默认模板，混进 active-nodes 下游会拼出 404
    cdn_cat = {"cdn_raw": {"default_url_template": "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}",
                           "nodes": [{"id": "jsd", "name": "JSD", "url": "cdn.jsdelivr.net"}]}}
    active = {"id": "jsd", "verified": True, "domain": "cdn.jsdelivr.net", "apex": "jsdelivr.net",
              "category": "cdn_raw"}
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"},
           extra_category=cdn_cat, active_node=active)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_mirrors_without_attribution_fails(tmp_path, monkeypatch):
    # 使用条款要求下游展示来源声明，mirrors 少这两项就是契约破了
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    mirror_path = tmp_path / "MIRRORS_FILE.json"
    payload = json.loads(mirror_path.read_text(encoding="utf-8"))
    payload.pop("attribution_required")
    _write(mirror_path, payload)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_health_field_mismatch_with_status_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {
        "status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z",
        "checks_total": 4, "checks_passed": 3,
    })
    mirror_path = tmp_path / "MIRRORS_FILE.json"
    payload = json.loads(mirror_path.read_text(encoding="utf-8"))
    payload["nodes"][0]["success_rate"] = 0.99
    _write(mirror_path, payload)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_health_counters_invalid_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {
        "status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z",
        "checks_total": 2, "checks_passed": 3,
    })
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_unknown_template_placeholder_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    path = tmp_path / "NODES_FILE.json"
    payload = json.loads(path.read_text(encoding="utf-8"))
    payload["categories"]["universal_proxy"]["nodes"][0]["url_template"] = "https://{node_url}/{github_url}/{ref}"
    _write(path, payload)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_category_without_nodes_field_does_not_crash(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    path = tmp_path / "NODES_FILE.json"
    payload = json.loads(path.read_text(encoding="utf-8"))
    payload["categories"]["universal_proxy"] = {"default_url_template": "{node_url}/{github_url}"}
    payload["total_nodes"] = 0
    _write(path, payload)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_range_false_without_reason_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {
        "status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z",
        "range_ok": False,
    })
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1


def test_mirrors_apex_mismatch_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    path = tmp_path / "MIRRORS_FILE.json"
    payload = json.loads(path.read_text(encoding="utf-8"))
    payload["nodes"][0]["apex"] = "wrong.example"
    _write(path, payload)
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1
