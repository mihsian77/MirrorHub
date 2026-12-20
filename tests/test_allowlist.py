"""对外节点清单白名单过滤：只放行 domain_allowlist.json 注册域内的节点"""
import json

import allowlist as al


def test_load_allowed_apex_reads_allowlist_file(tmp_path):
    p = tmp_path / "allow.json"
    p.write_text(json.dumps({"allowed_apex": ["Example.COM", " gh-proxy.org ", ""]}), encoding="utf-8")
    assert al.load_allowed_apex(str(p)) == {"example.com", "gh-proxy.org"}


def test_filter_allowlisted_matches_subdomain_by_apex():
    allowed = {"gh-proxy.org"}
    nodes = [
        {"id": "ok", "url": "https://cdn.gh-proxy.org", "domain": "cdn.gh-proxy.org"},
        {"id": "blocked", "url": "https://jiashu.1win.eu.org", "domain": "jiashu.1win.eu.org"},
    ]
    kept, skipped = al.filter_allowlisted(nodes, allowed)
    assert [n["id"] for n in kept] == ["ok"]
    assert skipped == ["blocked"]


def test_filter_allowlisted_falls_back_to_url_when_domain_missing():
    allowed = {"boringhex.top"}
    nodes = [
        {"id": "ok", "url": "https://github.boringhex.top"},
        {"id": "blocked", "url": "https://github.evil.example"},
    ]
    kept, skipped = al.filter_allowlisted(nodes, allowed)
    assert [n["id"] for n in kept] == ["ok"]
    assert skipped == ["blocked"]

def test_load_blocked_domains_reads_file(tmp_path):
    p = tmp_path / "block.json"
    p.write_text(json.dumps({"domains": ["Ghproxy.Imciel.com", " ", "a.example"]}), encoding="utf-8")
    assert al.load_blocked_domains(str(p)) == {"ghproxy.imciel.com", "a.example"}


def test_blocklist_matches_domain_and_subdomain():
    blocked = {"ghproxy.imciel.com"}
    assert al.is_blocked_host("ghproxy.imciel.com", blocked)
    assert al.is_blocked_host("cdn.ghproxy.imciel.com", blocked)
    assert not al.is_blocked_host("imciel.com", blocked)
    assert not al.is_blocked_host("gh-proxy.com", blocked)


def test_filter_excluded_drops_blocked_even_if_allowlisted():
    allowed = {"imciel.com", "gh-proxy.org"}
    blocked = {"ghproxy.imciel.com"}
    nodes = [
        {"id": "optout", "url": "https://ghproxy.imciel.com", "domain": "ghproxy.imciel.com"},
        {"id": "ok", "url": "https://gh-proxy.org", "domain": "gh-proxy.org"},
    ]
    kept, skipped = al.filter_excluded(nodes, allowed, blocked)
    assert [n["id"] for n in kept] == ["ok"]
    assert skipped == ["optout"]


def test_filter_blocked_domains_filters_domain_set():
    source = {"ghproxy.imciel.com", "cdn.ghproxy.imciel.com", "gh-proxy.org"}
    assert al.filter_blocked_domains(source, {"ghproxy.imciel.com"}) == {"gh-proxy.org"}
