#!/usr/bin/env python3
"""MirrorHub 节点自检 CLI

给下游用户排查"我的节点到底行不行"用：按契约拼出 raw / release 样本 URL，
跑一次真实内容比对，输出每项的 HTTP 状态、耗时和判定原因。

用法：
    python3 check-node.py https://gh.example.com
    python3 check-node.py https://a.com https://b.com --timeout 5
    python3 check-node.py --from mirrors.json --id gh-example-com

只依赖标准库。任何一项不过，退出码为 1。
"""
import argparse
import json
import re
import ssl
import sys
import time
import urllib.error
import urllib.request

# 与 scripts/contract.py 的 URL_CONTRACT 保持同一形状：{node}/<原始 github url>
RAW_SAMPLE = "https://raw.githubusercontent.com/octocat/Hello-World/master/README"
RAW_TEXT = "Hello World!"
RAW_MAX = 64

RELEASE_SAMPLE = "https://github.com/cli/cli/releases/download/v2.0.0/gh_2.0.0_checksums.txt"
RELEASE_REQUIRE = "gh_2.0.0_linux_amd64.tar.gz"
RELEASE_MAX = 65536
HASH_LINE = re.compile(r"^[0-9a-f]{64}\s+\S+")

ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE


def fetch(url, timeout, limit):
    t0 = time.time()
    req = urllib.request.Request(url, headers={"User-Agent": "MirrorHub-check/1"})
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=ctx) as r:
            body = r.read(limit)
            return r.status, body, int((time.time() - t0) * 1000), None
    except urllib.error.HTTPError as e:
        return e, b"", int((time.time() - t0) * 1000), "http"
    except Exception as e:
        return None, b"", int((time.time() - t0) * 1000), type(e).__name__


def is_html(text):
    head = text[:300].lstrip().lower()
    return head.startswith("<!doctype") or head.startswith("<html") or "<html" in head


def check_raw(node, timeout):
    url = f"{node}/{RAW_SAMPLE}"
    status, body, ms, err = fetch(url, timeout, 2048)
    if err:
        return dict(cap="raw", url=url, ok=False, ms=ms, reason=err, status=str(status))
    text = body.decode("utf-8", errors="ignore")
    if len(body) > RAW_MAX:
        reason = "html_landing" if is_html(text) else "content_mismatch"
    elif text.strip() != RAW_TEXT:
        reason = "html_landing" if is_html(text) else "content_mismatch"
    else:
        reason = None
    return dict(cap="raw", url=url, ok=reason is None, ms=ms, reason=reason, status=str(status))


def check_release(node, timeout):
    url = f"{node}/{RELEASE_SAMPLE}"
    status, body, ms, err = fetch(url, timeout, RELEASE_MAX)
    if err:
        return dict(cap="release", url=url, ok=False, ms=ms, reason=err, status=str(status))
    text = body.decode("utf-8", errors="ignore")
    lines = [ln.strip() for ln in text.splitlines() if HASH_LINE.match(ln.strip())]
    if len(body) > RELEASE_MAX:
        reason = "too_large"
    elif is_html(text):
        reason = "html_landing"
    elif len(lines) < 2:
        reason = "content_mismatch"
    elif RELEASE_REQUIRE not in text:
        reason = "content_mismatch"
    else:
        reason = None
    return dict(cap="release", url=url, ok=reason is None, ms=ms, reason=reason, status=str(status))


def check_node(node, timeout):
    results = [check_raw(node, timeout), check_release(node, timeout)]
    ok = any(r["ok"] for r in results)
    return dict(node=node, ok=ok, checks=results)


def load_nodes_from_mirrors(path, node_id):
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    nodes = data.get("nodes") or []
    if node_id:
        nodes = [n for n in nodes if n.get("id") == node_id]
        if not nodes:
            sys.exit(f"mirrors.json 里没有 id={node_id}")
    return [n["url"] for n in nodes]


def main():
    ap = argparse.ArgumentParser(description="按契约自检 MirrorHub 节点")
    ap.add_argument("nodes", nargs="*", help="节点 URL，可给多个")
    ap.add_argument("--from", dest="from_file", help="从 mirrors.json 读节点（配合 --id）")
    ap.add_argument("--id", dest="node_id", help="只查某个节点 id")
    ap.add_argument("--timeout", type=int, default=10)
    ap.add_argument("--json", action="store_true", help="输出 JSON")
    args = ap.parse_args()

    targets = list(args.nodes)
    if args.from_file:
        targets += load_nodes_from_mirrors(args.from_file, args.node_id)
    if not targets:
        ap.error("至少给一个节点 URL，或用 --from mirrors.json")

    out = [check_node(t.rstrip("/"), args.timeout) for t in targets]

    if args.json:
        print(json.dumps(out, ensure_ascii=False, indent=2))
    else:
        for item in out:
            print(f"{'PASS' if item['ok'] else 'FAIL'}  {item['node']}")
            for c in item["checks"]:
                mark = "ok  " if c["ok"] else "fail"
                print(f"  [{mark}] {c['cap']:<7} http={c['status']:<4} {c['ms']:>4}ms"
                      + (f"  reason={c['reason']}" if c["reason"] else ""))
    return 0 if all(i["ok"] for i in out) else 1


if __name__ == "__main__":
    sys.exit(main())
