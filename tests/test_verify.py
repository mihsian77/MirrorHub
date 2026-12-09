import test_nodes


def test_exact_match_ok():
    body = b"Hello World!\n"
    assert test_nodes._verify(body, {"kind": "exact", "text": "Hello World!"}) == (True, None)


def test_exact_mismatch():
    ok, reason = test_nodes._verify(b"Hello World!", {"kind": "exact", "text": "Hello"})
    assert (ok, reason) == (False, "content_mismatch")


def test_length_upper_bound():
    ok, reason = test_nodes._verify(b"x" * 100, {"kind": "exact", "text": "x" * 100, "max_len": 64})
    assert (ok, reason) == (False, "content_mismatch")


def test_html_landing_detected():
    body = b"<!DOCTYPE html><html><body>welcome</body></html>"
    assert test_nodes._verify(body, {"kind": "checksums"}) == (False, "html_landing")


def test_checksums_requires_hash_lines_and_file():
    line = "a" * 64 + "  gh_2.0.0_linux_amd64.tar.gz"
    body = (line + "\n" + "b" * 64 + "  other.tgz\n").encode()
    exp = {"kind": "checksums", "min_hash_lines": 2, "require": ["gh_2.0.0_linux_amd64.tar.gz"]}
    assert test_nodes._verify(body, exp) == (True, None)
    exp_bad = {"kind": "checksums", "min_hash_lines": 3, "require": ["gh_2.0.0_linux_amd64.tar.gz"]}
    assert test_nodes._verify(body, exp_bad) == (False, "content_mismatch")


def test_gitrefs_smart_http():
    body = b"001e# service=git-upload-pack\n0000"
    assert test_nodes._verify(body, {"kind": "gitrefs"}) == (True, None)
    html = b"<html>sign in</html>"
    assert test_nodes._verify(html, {"kind": "gitrefs"}) == (False, "html_landing")


def test_json_kind():
    body = b'{"ok": true, "items": []}'
    assert test_nodes._verify(body, {"kind": "json", "require": ["items"]}) == (True, None)
    assert test_nodes._verify(body, {"kind": "json", "require": ["missing"]}) == (False, "content_mismatch")


def test_bad_template_isolated_as_offline():
    # 占位符多写一个就会让 format 抛 KeyError，不能拖垮整轮巡检
    node = {"id": "bad", "url": "https://bad.example.com",
            "url_template": "https://{node_url}/{github_url}/{ref}"}
    r = test_nodes.test_node("bad", node, "universal_proxy")
    assert r["status"] == "offline"
    assert r["fail_reason"] == "exception"
