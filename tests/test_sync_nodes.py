"""节点同步脚本：域名提取、ID 编码与 pending 写入。"""
import json

import sync_nodes


def _write(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")


def test_generate_node_id_avoids_dot_hyphen_collision():
    assert sync_nodes.generate_node_id("example.com") == "example-com"
    assert sync_nodes.generate_node_id("a.b.com") == "a-b-com"
    assert sync_nodes.generate_node_id("a-b.com") == "a--b-com"
    assert sync_nodes.generate_node_id("a-b.com") != sync_nodes.generate_node_id("a.b.com")


def test_extract_domains_from_text_only_keeps_proxy_prefix():
    text = (
        "https://proxy.example.com/https://github.com/owner/repo "
        "https://another.example/github.com/owner/repo "
        "https://github.com/owner/repo"
    )
    assert sync_nodes.extract_domains_from_text(text) == {
        "proxy.example.com", "another.example",
    }


def test_extract_domains_generic_filters_known_noise():
    text = "https://www.good-proxy.example/path https://github.com/a/b https://x.github.io/a https://cdn.jsdelivr.net/x"
    assert sync_nodes.extract_domains_generic(text) == {"good-proxy.example"}


def test_clean_and_recent_dead_domains():
    assert sync_nodes.clean_domain("Example.COM),;") == "example.com"
    graveyard = {"nodes": [
        {"url": "https://old.example/", "removed_at": "2026-01-01T00:00:00Z"},
        {"url": "https://new.example/", "removed_at": "2026-12-20T00:00:00Z"},
        {"url": "https://missing-date.example/", "removed_at": ""},
    ]}
    assert sync_nodes.recently_dead_domains(graveyard, "2026-12-01T00:00:00Z") == {"new.example"}


def test_main_adds_only_fresh_domains_and_respects_opt_out(tmp_path, monkeypatch):
    sources = {"sources": [{"name": "test", "enabled": True, "domains": [
        "existing.com", "pending.com", "dead.com", "optout.com", "fresh.com", "fresh.com",
    ]}]}
    nodes = {"categories": {"universal_proxy": {"nodes": [{"url": "https://existing.com"}]}}}
    pending = {"nodes": [{"id": "pending-com", "url": "https://pending.com"}]}
    graveyard = {"nodes": [{"url": "https://dead.com", "removed_at": "2099-01-01T00:00:00Z"}]}
    paths = {
        "SOURCES_FILE": tmp_path / "sources.json",
        "NODES_FILE": tmp_path / "nodes.json",
        "PENDING_FILE": tmp_path / "pending.json",
        "GRAVEYARD_FILE": tmp_path / "graveyard.json",
    }
    _write(paths["SOURCES_FILE"], sources)
    _write(paths["NODES_FILE"], nodes)
    _write(paths["PENDING_FILE"], pending)
    _write(paths["GRAVEYARD_FILE"], graveyard)
    for name, path in paths.items():
        monkeypatch.setattr(sync_nodes, name, str(path))
    monkeypatch.setattr(sync_nodes, "load_blocked_domains", lambda: {"optout.com"})
    monkeypatch.setattr(sync_nodes, "code_search_domains", lambda cfg: set())

    sync_nodes.main()

    out = json.loads(paths["PENDING_FILE"].read_text(encoding="utf-8"))
    ids = [node["id"] for node in out["nodes"]]
    assert ids.count("fresh-com") == 1
    assert "existing-com" not in ids
    assert "dead-com" not in ids
    assert "optout-com" not in ids
    assert set(ids) == {"pending-com", "fresh-com"}
    assert out["updated_at"].endswith("Z")

def test_collect_repo_domains_ignores_arbitrary_readme_links(monkeypatch):
    readme = "# 工具导航\nhttps://chathub.gg https://mitmproxy.org\nhttps://mirror.good.example/https://github.com/a/b\n".encode()

    class Resp:
        def __enter__(self):
            return self

        def __exit__(self, *a):
            pass

        def read(self):
            return readme

    monkeypatch.setattr(sync_nodes.urllib.request, "urlopen", lambda *a, **k: Resp())
    found = sync_nodes._collect_domains_from_repos([{"full_name": "x/y", "default_branch": "main"}])
    assert found == {"mirror.good.example"}
