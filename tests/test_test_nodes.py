"""测速样本配置：版本号从 checksums 样本地址推导。"""
import test_nodes


def test_release_expect_follows_sample_url_version():
    expected = test_nodes.release_expect(
        "https://github.com/cli/cli/releases/download/v2.108.0/gh_2.108.0_checksums.txt"
    )
    assert expected["kind"] == "checksums"
    assert expected["require"] == ["gh_2.108.0_linux_amd64.tar.gz"]
    assert expected["min_hash_lines"] == 2


def test_release_expect_falls_back_when_url_unknown():
    expected = test_nodes.release_expect("https://example.com/sample.txt")
    assert expected["require"] == ["gh_2.108.0_linux_amd64.tar.gz"]

class _FakeResp:
    def __init__(self, status, content_range="", body=b"", headers=None):
        self.status = status
        self._range = content_range
        self._body = body
        self._pos = 0
        self.headers = headers or {}

    def getheader(self, name, default=None):
        if name.lower() == "content-range":
            return self._range
        return self.headers.get(name, default)

    def read(self, n=-1):
        if n is None or n < 0:
            n = len(self._body) - self._pos
        chunk = self._body[self._pos:self._pos + n]
        self._pos += len(chunk)
        return chunk

    def close(self):
        pass


def _range_patch(monkeypatch, resp):
    monkeypatch.setattr(test_nodes.urllib.request, "urlopen", lambda *a, **k: resp)


def test_range_probe_accepts_exact_content_range_and_bytes(monkeypatch):
    body = b"x" * (test_nodes.RANGE_BYTES)
    _range_patch(monkeypatch, _FakeResp(206, f"bytes 0-{test_nodes.RANGE_BYTES - 1}/{test_nodes.RANGE_SAMPLE_TOTAL}", body))
    assert test_nodes._range_probe("https://x.invalid/a", test_nodes.RANGE_BYTES - 1, test_nodes.RANGE_SAMPLE_TOTAL) == (True, None)


def test_range_probe_rejects_forged_total_and_html(monkeypatch):
    body = b"x" * test_nodes.RANGE_BYTES
    _range_patch(monkeypatch, _FakeResp(206, f"bytes 0-{test_nodes.RANGE_BYTES - 1}/172164", body))
    assert test_nodes._range_probe("https://x.invalid/a", test_nodes.RANGE_BYTES - 1, test_nodes.RANGE_SAMPLE_TOTAL) == (False, "bad_content_range")
    _range_patch(monkeypatch, _FakeResp(206, f"bytes 0-{test_nodes.RANGE_BYTES - 1}/{test_nodes.RANGE_SAMPLE_TOTAL}", b"<html>" + b"x" * (test_nodes.RANGE_BYTES - 6)))
    assert test_nodes._range_probe("https://x.invalid/a", test_nodes.RANGE_BYTES - 1, test_nodes.RANGE_SAMPLE_TOTAL) == (False, "range_content_mismatch")


def test_range_probe_marks_200_as_unsupported(monkeypatch):
    _range_patch(monkeypatch, _FakeResp(200, "", b""))
    assert test_nodes._range_probe("https://x.invalid/a", 0, 10) == (False, "range_unsupported")


def test_build_sample_url_handles_templates():
    node = {"url": "https://gh.example", "url_template": "{node_url}/{github_url}"}
    assert test_nodes.build_sample_url(node, "universal_proxy", test_nodes.RANGE_SAMPLE_URL) == "https://gh.example/" + test_nodes.RANGE_SAMPLE_URL
    cdn = {"url": "https://cdn.example", "url_template": "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}"}
    assert test_nodes.build_sample_url(cdn, "cdn_raw", test_nodes.RANGE_SAMPLE_URL) == "https://cdn.example/gh/torvalds/linux@v6.6/MAINTAINERS"


def test_check_ranges_only_probes_declared_capabilities(monkeypatch):
    calls = []
    def fake(url, end, total):
        calls.append((url, end, total))
        return True, None
    monkeypatch.setattr(test_nodes, "_range_probe", fake)
    node = {"url": "https://gh.example", "url_template": "{node_url}/{github_url}"}
    out = test_nodes.check_ranges(node, "universal_proxy", ["raw"])
    assert out["range_ok"] is True and out["range_error"] is None
    assert out["release_range_ok"] is None
    assert len(calls) == 1
    out = test_nodes.check_ranges(node, "universal_proxy", ["raw", "release"])
    assert out["release_range_ok"] is True
    assert len(calls) == 3
