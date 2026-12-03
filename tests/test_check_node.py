"""check-node.py 的自检逻辑：本地起一个假节点，验四类判定"""
import http.server
import threading
import pytest

import os
import importlib.util

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
_spec = importlib.util.spec_from_file_location("check_node", os.path.join(ROOT, "tools", "check-node.py"))
check_node = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(check_node)

CHECKSUMS = (
    "0f2b1b0f2e2c1e6a9a1b6c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c0d1e2f  gh_2.0.0_linux_amd64.tar.gz\n"
    "1f2b1b0f2e2c1e6a9a1b6c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c0d1e2f  gh_2.0.0_linux_386.tar.gz\n"
)


class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_GET(self):
        if self.path.startswith("/suspend"):
            body = b"Suspent due to abuse report."
        elif self.path.startswith("/landing"):
            body = b"<!DOCTYPE html><html><body>proxy</body></html>"
        elif "README" in self.path:
            body = b"Hello World!"
        elif "checksums" in self.path:
            body = CHECKSUMS.encode()
        else:
            body = b"whatever"
        self.send_response(200)
        self.send_header("Content-Type", "text/plain")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


@pytest.fixture(scope="module")
def server():
    srv = http.server.HTTPServer(("127.0.0.1", 0), Handler)
    t = threading.Thread(target=srv.serve_forever, daemon=True)
    t.start()
    yield f"http://127.0.0.1:{srv.server_port}"
    srv.shutdown()


def test_ok_node(server):
    # 路径里带 README 的返 exact 内容，带 checksums 的返校验和列表 → 两项都过
    r = check_node.check_node(server, 5)
    assert r["ok"] is True
    assert all(c["ok"] for c in r["checks"])


def test_soft_200_body(server):
    # 200 但正文是别的东西（如 abuse report 页），必须判失败
    r = check_node.check_node(server + "/suspend", 5)
    assert r["ok"] is False
    assert {c["reason"] for c in r["checks"]} == {"content_mismatch"}


def test_html_landing(server):
    r = check_node.check_node(server + "/landing", 5)
    assert r["ok"] is False
    assert {c["reason"] for c in r["checks"]} == {"html_landing"}


def test_unreachable():
    # 连不上必须是网络类原因，而不是 content_mismatch
    r = check_node.check_node("http://127.0.0.1:1", 2)
    assert r["ok"] is False
    assert all(c["reason"] and c["reason"] != "content_mismatch" for c in r["checks"])
