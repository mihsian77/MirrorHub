"""反馈服务巡检：入口、配置与签名异常判定。"""
import base64
import json

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

import check_service_health as csh


def _keypair():
    key = Ed25519PrivateKey.generate()
    pub = key.public_key().public_bytes(
        serialization.Encoding.Raw, serialization.PublicFormat.Raw
    )
    return key, base64.b64encode(pub).decode()


def _resp(status, content_type, body, error=""):
    return status, content_type, body, error


def test_run_checks_passes_with_valid_route_and_signature(monkeypatch):
    key, pub = _keypair()
    cfg = b'{"relay_urls":["https://relay.example"]}'
    sig = base64.b64encode(key.sign(cfg)).decode().encode()
    seen_headers = {}
    responses = {
        "https://svc.example/v1/feedback": _resp(
            405, "application/json", b'{"ok":false,"error":"method_not_allowed"}'
        ),
        "https://svc.example/v1/config/feedback.json": _resp(200, "application/json", cfg),
        "https://svc.example/v1/config/feedback.sig": _resp(200, "text/plain", sig),
        "https://svc.example/v1/health/feedback": _resp(
            200,
            "application/json",
            b'{"ok":true,"projects":[{"project":"mirrorhub","ok":true}]}',
        ),
    }

    def fake_fetch(url, timeout=10, headers=None):
        seen_headers[url] = headers
        return responses[url]

    monkeypatch.setattr(csh, "fetch", fake_fetch)

    results = csh.run_checks("https://svc.example/", public_key_b64=pub, health_token="health-secret")

    assert all(ok for _, ok, _ in results), results
    assert seen_headers["https://svc.example/v1/health/feedback"] == {
        "Authorization": "Bearer health-secret"
    }


def test_run_checks_retries_transient_failure(monkeypatch):
    key, pub = _keypair()
    cfg = b'{"relay_urls":["https://relay.example"]}'
    sig = base64.b64encode(key.sign(cfg)).decode().encode()
    calls = {"sig": 0}

    def fake_fetch(url, timeout=10, headers=None):
        if url.endswith("/v1/feedback"):
            return _resp(405, "application/json", b'{"ok":false,"error":"method_not_allowed"}')
        if url.endswith("/v1/health/feedback"):
            return _resp(200, "application/json", b'{"ok":true,"projects":[{"project":"mirrorhub","ok":true}]}')
        if url.endswith("/v1/config/feedback.json"):
            return _resp(200, "application/json", cfg)
        calls["sig"] += 1
        if calls["sig"] == 1:
            return _resp(0, "", b"", "Remote end closed connection without response")
        return _resp(200, "text/plain", sig)

    monkeypatch.setattr(csh, "fetch", fake_fetch)
    monkeypatch.setattr(csh.time, "sleep", lambda _: None)

    results = csh.run_checks(
        "https://svc.example",
        public_key_b64=pub,
        attempts=2,
        health_token="health-secret",
    )

    assert all(ok for _, ok, _ in results), results
    assert calls["sig"] == 2


def test_sso_or_static_html_is_not_accepted(monkeypatch):
    monkeypatch.setattr(
        csh, "fetch",
        lambda url, timeout=10: _resp(200, "text/html", b"<html>login</html>"),
    )

    ok, detail = csh.check_feedback_route("https://svc.example")

    assert ok is False
    assert "HTTP 200" in detail


def test_redirect_is_reported(monkeypatch):
    monkeypatch.setattr(csh, "fetch", lambda url, timeout=10: _resp(302, "text/html", b""))
    ok, detail = csh.check_feedback_route("https://svc.example")
    assert ok is False
    assert "302" in detail and "拦截" in detail


def test_config_rejects_tampered_signature(monkeypatch):
    key, pub = _keypair()
    cfg = b'{"relay_urls":["https://relay.example"]}'
    sig = base64.b64encode(key.sign(b'{"relay_urls":["https://other.example"]}')).decode().encode()
    responses = {
        "https://svc.example/v1/config/feedback.json": _resp(200, "application/json", cfg),
        "https://svc.example/v1/config/feedback.sig": _resp(200, "text/plain", sig),
    }
    monkeypatch.setattr(csh, "fetch", lambda url, timeout=10: responses[url])

    ok, detail = csh.check_feedback_config("https://svc.example", public_key_b64=pub)

    assert ok is False
    assert "签名校验失败" in detail


def test_config_rejects_empty_relay_list(monkeypatch):
    key, pub = _keypair()
    cfg = b'{"relay_urls":[]}'
    sig = base64.b64encode(key.sign(cfg)).decode().encode()
    responses = {
        "https://svc.example/v1/config/feedback.json": _resp(200, "application/json", cfg),
        "https://svc.example/v1/config/feedback.sig": _resp(200, "text/plain", sig),
    }
    monkeypatch.setattr(csh, "fetch", lambda url, timeout=10: responses[url])

    ok, detail = csh.check_feedback_config("https://svc.example", public_key_b64=pub)

    assert ok is False
    assert "relay_urls" in detail


def test_write_health_requires_token(monkeypatch):
    def fail_fetch(*args, **kwargs):
        raise AssertionError("缺少 HEALTH_CHECK_TOKEN 时不应发出请求")

    monkeypatch.setattr(csh, "fetch", fail_fetch)
    ok, detail = csh.check_feedback_write_health("https://svc.example", "")
    assert ok is False
    assert "HEALTH_CHECK_TOKEN" in detail


def test_write_health_reports_failed_project(monkeypatch):
    monkeypatch.setattr(
        csh,
        "fetch",
        lambda url, timeout=10, headers=None: _resp(
            503,
            "application/json",
            b'{"ok":false,"projects":[{"project":"mirrorhub","ok":true},{"project":"emubox","ok":false,"error":"token_invalid"}]}',
        ),
    )
    ok, detail = csh.check_feedback_write_health("https://svc.example", "secret")
    assert ok is False
    assert "emubox:token_invalid" in detail


def test_write_health_accepts_all_projects_ok(monkeypatch):
    monkeypatch.setattr(
        csh,
        "fetch",
        lambda url, timeout=10, headers=None: _resp(
            200,
            "application/json",
            b'{"ok":true,"projects":[{"project":"mirrorhub","ok":true},{"project":"emubox","ok":true}]}',
        ),
    )
    ok, detail = csh.check_feedback_write_health("https://svc.example", "secret")
    assert ok is True
    assert "2 个项目" in detail


def test_write_health_reports_missing_expected_project(monkeypatch):
    monkeypatch.setattr(
        csh,
        "fetch",
        lambda url, timeout=10, headers=None: _resp(
            200,
            "application/json",
            b'{"ok":true,"projects":[{"project":"mirrorhub","ok":true}]}',
        ),
    )
    ok, detail = csh.check_feedback_write_health(
        "https://svc.example", "secret", expected_projects=["mirrorhub", "emubox"]
    )
    assert ok is False
    assert "emubox" in detail


def test_main_checks_default_expected_projects(monkeypatch):
    captured = {}

    def fake_run_checks(base, **kwargs):
        captured.update(kwargs)
        return [("feedback_route", True, "ok")]

    monkeypatch.setattr(csh, "run_checks", fake_run_checks)
    assert csh.main(["--base-url", "https://svc.example"]) == 0
    assert captured["expected_projects"] == ",".join(csh.DEFAULT_EXPECTED_PROJECTS)


def test_main_notifies_on_failure_and_exits_nonzero(monkeypatch):
    calls = []
    monkeypatch.setattr(
        csh, "run_checks",
        lambda base, **kwargs: [("feedback_route", False, "入口挂了")],
    )
    monkeypatch.setattr(csh, "send_feishu", lambda title, lines: calls.append((title, lines)) or True)

    assert csh.main(["--base-url", "https://svc.example"]) == 1
    assert calls and calls[0][0] == "[MirrorHub] 反馈服务异常"
    assert any("入口挂了" in line for line in calls[0][1])


def test_main_no_notify_and_success(monkeypatch):
    calls = []
    monkeypatch.setattr(csh, "send_feishu", lambda title, lines: calls.append(title) or True)
    monkeypatch.setattr(csh, "run_checks", lambda base, **kwargs: [("feedback_route", False, "x")])
    assert csh.main(["--base-url", "https://svc.example", "--no-notify"]) == 1
    assert calls == []

    monkeypatch.setattr(csh, "run_checks", lambda base, **kwargs: [("feedback_route", True, "ok")])
    assert csh.main(["--base-url", "https://svc.example"]) == 0
    assert calls == []


def test_default_base_url_uses_first_relay(tmp_path, monkeypatch):
    p = tmp_path / "feedback.json"
    p.write_text(json.dumps({"relay_urls": ["https://relay.example/"]}), encoding="utf-8")
    monkeypatch.setattr(csh, "FEEDBACK_FILE", str(p))
    assert csh.default_base_url() == "https://relay.example"