import importlib.util
import json
import os

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _load_readme_generator():
    path = os.path.join(REPO_ROOT, "scripts", "generate_readme.py")
    spec = importlib.util.spec_from_file_location("generate_readme_under_test", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_巡检脚本不关闭_tls_校验():
    for rel in ("scripts/test_nodes.py", "tools/check-node.py"):
        text = open(os.path.join(REPO_ROOT, rel), encoding="utf-8").read()
        assert "CERT_NONE" not in text, rel
        assert "_create_unverified_context" not in text, rel
        assert "check_hostname = False" not in text, rel


def test_readme只收录白名单内在线且校验通过的节点(tmp_path, monkeypatch):
    mod = _load_readme_generator()
    nodes = {
        "categories": {
            "universal_proxy": {
                "nodes": [
                    {"id": "good", "name": "GoodMirror", "url": "https://a.example.com", "domain": "a.example.com"},
                    {"id": "dup", "name": "DupMirror", "url": "https://a.example.com", "domain": "a.example.com"},
                    {"id": "unverified", "name": "UnverifiedMirror", "url": "https://b.example.com", "domain": "b.example.com"},
                    {"id": "outside", "name": "OutsideMirror", "url": "https://evil.example", "domain": "evil.example"},
                    {"id": "flaky", "name": "FlakyMirror", "url": "https://c.example.com", "domain": "c.example.com"},
                ]
            }
        }
    }
    status = {
        "checked_at": "2026-01-02T03:04:05Z",
        "summary": {},
        "nodes": {
            "good": {"status": "online", "verified": True, "avg_latency_ms": 80, "bandwidth_mbps": 2.5},
            "dup": {"status": "online", "verified": True, "avg_latency_ms": 20},
            "unverified": {"status": "online", "verified": False, "avg_latency_ms": 10},
            "outside": {"status": "online", "verified": True, "avg_latency_ms": 5},
            "flaky": {"status": "unstable", "verified": False, "consecutive_failures": 3},
        },
    }
    for name, obj in (("nodes.json", nodes), ("status.json", status), ("graveyard.json", {"nodes": []})):
        (tmp_path / name).write_text(json.dumps(obj, ensure_ascii=False), encoding="utf-8")
    readme = tmp_path / "README.md"
    monkeypatch.setattr(mod, "NODES_FILE", str(tmp_path / "nodes.json"))
    monkeypatch.setattr(mod, "STATUS_FILE", str(tmp_path / "status.json"))
    monkeypatch.setattr(mod, "GRAVEYARD_FILE", str(tmp_path / "graveyard.json"))
    monkeypatch.setattr(mod, "README_FILE", str(readme))
    monkeypatch.setattr(mod, "load_allowed_apex", lambda: {"example.com"})
    monkeypatch.setattr(mod, "load_blocked_domains", lambda: set())
    mod.main()
    text = readme.read_text(encoding="utf-8")
    assert "GoodMirror" in text
    assert "DupMirror" not in text, "同域名应只保留一个"
    assert "UnverifiedMirror" not in text, "未通过内容校验不应进榜"
    assert "OutsideMirror" not in text, "白名单外不应进榜"
    assert "FlakyMirror" in text
    assert "未做内容校验" in text


def test_health_check推送失败不再被吞():
    text = open(os.path.join(REPO_ROOT, ".github", "workflows", "health-check.yml"), encoding="utf-8").read()
    assert "set -euo pipefail" in text
    assert "git push origin HEAD:main" in text
    assert "git pull --no-rebase -X theirs origin main" in text
    # 清理步骤必须 always 执行；失败告警放在工作流末尾且只在失败时触发
    cleanup_at = text.index("name: 8. 清理旧工作流记录")
    alert_at = text.index("name: 失败告警")
    assert alert_at > cleanup_at
    assert "if: always()" in text[cleanup_at:alert_at]
    assert "if: failure()" in text[alert_at:]
    assert "|| echo" not in text