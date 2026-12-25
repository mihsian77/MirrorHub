"""飞书推送脚本：未配置、发送、失败与状态变化文案。"""
import json
import sys

import notify_feishu


def _write(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")


def test_send_feishu_skips_without_webhook(monkeypatch, capsys):
    monkeypatch.setattr(notify_feishu, "WEBHOOK", "")
    assert notify_feishu.send_feishu("标题", ["一行"]) is False
    assert "未配置 FEISHU_WEBHOOK" in capsys.readouterr().out


def test_send_feishu_posts_payload(monkeypatch):
    captured = {}

    class Response:
        def close(self):
            pass

    def fake_urlopen(request, timeout=0):
        captured["url"] = request.full_url
        captured["payload"] = json.loads(request.data.decode("utf-8"))
        captured["timeout"] = timeout
        return Response()

    monkeypatch.setattr(notify_feishu, "WEBHOOK", "https://hook.example/feishu")
    monkeypatch.setattr(notify_feishu.urllib.request, "urlopen", fake_urlopen)
    assert notify_feishu.send_feishu("标题", ["第一行", "第二行"]) is True
    assert captured["url"] == "https://hook.example/feishu"
    assert captured["timeout"] == 10
    assert captured["payload"] == {
        "msg_type": "text",
        "content": {"text": "标题\n第一行\n第二行"},
    }


def test_send_feishu_failure_returns_false(monkeypatch, capsys):
    def fail(*args, **kwargs):
        raise OSError("network down")

    monkeypatch.setattr(notify_feishu, "WEBHOOK", "https://hook.example/feishu")
    monkeypatch.setattr(notify_feishu.urllib.request, "urlopen", fail)
    assert notify_feishu.send_feishu("标题", ["一行"]) is False
    assert "飞书推送失败" in capsys.readouterr().out


def test_main_formats_changes_and_summary(tmp_path, monkeypatch):
    changes = tmp_path / "changes.json"
    status = tmp_path / "status.json"
    _write(changes, {
        "generated_at": "2026-12-25T00:00:00Z",
        "changes": [
            {"type": "new_node", "id": "new", "category": "universal_proxy", "latency": 80},
            {"type": "recovered", "id": "back", "from": "unstable", "latency": 90},
            {"type": "unstable", "id": "slow", "failures": 2},
            {"type": "dead", "id": "gone", "failures": 5},
        ],
    })
    _write(status, {"summary": {"online": 3, "unstable": 1, "unverified": 2, "dead": 4}})
    monkeypatch.setattr(notify_feishu, "CHANGES_FILE", str(changes))
    monkeypatch.setattr(notify_feishu, "STATUS_FILE", str(status))
    calls = []
    monkeypatch.setattr(notify_feishu, "send_feishu", lambda title, lines: calls.append((title, lines)) or True)
    monkeypatch.setattr(sys, "argv", ["notify_feishu.py"])

    notify_feishu.main()

    title, lines = calls[0]
    text = "\n".join(lines)
    assert title == "[MirrorHub] 健康检查 - 4 项变化"
    assert "检查时间: 2026-12-25T00:00:00Z" in text
    assert "🆕 新节点加入 (1):" in text and "new (universal_proxy) - 80ms" in text
    assert "✅ 节点恢复 (1):" in text and "back: unstable → online (90ms)" in text
    assert "⚠️ 节点不稳定 (1):" in text
    assert "slow: 连续失败 2 次" in text
    assert "⚰️ 节点彻底失效 (1):" in text and "gone: 连续失败 5 次，已移入 graveyard" in text
    assert "📊 当前状态: ✅3 ⚠️1 ❓2 ⚰️4" in text


def test_main_failure_mode_and_missing_file(tmp_path, monkeypatch):
    calls = []
    monkeypatch.setattr(notify_feishu, "send_feishu", lambda title, lines: calls.append((title, lines)) or True)
    monkeypatch.setattr(notify_feishu, "CHANGES_FILE", str(tmp_path / "missing.json"))
    monkeypatch.setattr(sys, "argv", ["notify_feishu.py"])
    notify_feishu.main()
    assert calls == []

    monkeypatch.setattr(sys, "argv", ["notify_feishu.py", "--failure", "https://github.com/run/1"])
    notify_feishu.main()
    assert calls[0][0] == "[MirrorHub] 健康检查失败"
    assert "run: https://github.com/run/1" in calls[0][1]