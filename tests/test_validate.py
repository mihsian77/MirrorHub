import json
import os
import shutil

import pytest

import validate

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _write(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")


def _setup(tmp_path, monkeypatch, status_entry):
    docs = tmp_path / "docs"
    docs.mkdir()
    shutil.copy(os.path.join(REPO_ROOT, "docs", "integration.md"), docs / "integration.md")

    nodes = {"categories": {"universal_proxy": {"nodes": [
        {"id": "gp", "name": "GP", "url": "https://gp.example.com", "supports": ["raw"]}]}},
        "total_nodes": 1}
    _write(tmp_path / "NODES_FILE.json", nodes)
    _write(tmp_path / "SOURCES_FILE.json", {"sources": []})
    _write(tmp_path / "PENDING_FILE.json", {"nodes": []})
    _write(tmp_path / "STATUS_FILE.json", {"nodes": {"gp": status_entry}})
    _write(tmp_path / "GRAVEYARD_FILE.json", {"nodes": []})
    _write(tmp_path / "ACTIVE_FILE.json", {"total_online": 1, "distinct_domains": 1, "nodes": [
        {"id": "gp", "verified": True, "domain": "gp.example.com", "apex": "example.com"}]})
    _write(tmp_path / "MIRRORS_FILE.json", {"schema_version": "1", "count": 1,
                                            "contract": {"raw": "x"},
                                            "nodes": [{"id": "gp", "capabilities": ["raw"]}]})

    for name in ("NODES_FILE", "SOURCES_FILE", "PENDING_FILE", "STATUS_FILE",
                 "GRAVEYARD_FILE", "ACTIVE_FILE", "MIRRORS_FILE"):
        monkeypatch.setattr(validate, name, str(tmp_path / f"{name}.json"))
    monkeypatch.setattr(validate, "INTEGRATION_DOC", str(docs / "integration.md"))


def test_consistent_repo_passes(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "online", "verified": True, "verified_at": "2026-12-01T00:00:00Z"})
    validate.main()


def test_stale_verified_fails(tmp_path, monkeypatch):
    _setup(tmp_path, monkeypatch, {"status": "unstable", "verified": True,
                                   "verified_at": "2026-12-01T00:00:00Z"})
    with pytest.raises(SystemExit) as exc:
        validate.main()
    assert exc.value.code == 1
