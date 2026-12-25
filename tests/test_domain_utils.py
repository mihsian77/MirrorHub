from domain_utils import apex, host_of, spread_by_apex


def test_host_of_strips_scheme_port_and_case():
    assert host_of("https://CDN.Gh-Proxy.org:8443/x") == "cdn.gh-proxy.org"
    assert host_of("http://example.com/path") == "example.com"
    assert host_of("example.com") == "example.com"


def test_apex_groups_subdomains():
    assert apex("https://cdn.gh-proxy.org") == "gh-proxy.org"
    assert apex("https://v6.gh-proxy.org") == "gh-proxy.org"
    assert apex("https://testingcf.jsdelivr.net") == "jsdelivr.net"
    assert apex("https://git.820828.xyz") == "820828.xyz"


def test_apex_handles_two_level_suffix():
    assert apex("https://a.b.com.cn") == "b.com.cn"
    assert apex("https://gh.noki.eu.org") == "noki.eu.org"
    assert apex("https://a.b.noki.eu.org") == "noki.eu.org"


def test_spread_keeps_one_entry_per_apex_first():
    items = [
        {"domain": "cdn.gh-proxy.org"},
        {"domain": "v6.gh-proxy.org"},
        {"domain": "gh-proxy.com"},
    ]
    out = spread_by_apex(items, 3, key=lambda n: n["domain"])
    assert [n["domain"] for n in out][:2] == ["cdn.gh-proxy.org", "gh-proxy.com"]


def test_spread_backfills_after_all_apexes():
    items = [{"domain": d} for d in ("a.one.org", "b.one.org", "two.org")]
    out = spread_by_apex(items, 3, key=lambda n: n["domain"])
    assert [n["domain"] for n in out] == ["a.one.org", "two.org", "b.one.org"]


def test_spread_empty_and_limit():
    assert spread_by_apex([], 5, key=lambda n: n) == []
    items = [{"domain": "x.org"}, {"domain": "y.org"}]
    assert len(spread_by_apex(items, 1, key=lambda n: n["domain"])) == 1
