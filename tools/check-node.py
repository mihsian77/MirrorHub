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

__version__ = "1.0.0"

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


def render(template, node, with_github_url):
    """按节点模板拼样本 URL；with_github_url=True 用 {github_url}，否则拆成 owner/repo/ref/path"""
    if with_github_url:
        return template.format(node_url=node_url_for(node, template),
                               github_url=RAW_SAMPLE if with_github_url == "raw" else RELEASE_SAMPLE)
    return template.format(node_url=node_url_for(node, template),
                           owner="octocat", repo="Hello-World", ref="master", path="README")


def node_url_for(node, template):
    """模板自己带协议时（https://{node_url}/...）传裸域名，否则传完整 url"""
    t = template.lstrip()
    if t.startswith("https://{node_url") or t.startswith("http://{node_url"):
        return re.sub(r"^https?://", "", node).rstrip("/")
    return node.rstrip("/")


def sample_url(node, template, kind):
    """kind: raw / release。模板为空时按 contract 的通用前缀形态拼。"""
    if not template or "{github_url}" in template:
        return node.rstrip("/") + "/" + (RAW_SAMPLE if kind == "raw" else RELEASE_SAMPLE)
    if kind == "raw":
        return render(template, node, False)
    return None  # 非通用代理（如 cdn_raw）没有 release 形态


def check_raw(node, timeout, template=None):
    url = sample_url(node, template, "raw")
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


def check_release(node, timeout, template=None):
    url = sample_url(node, template, "release")
    if url is None:
        return dict(cap="release", url="", ok=True, skipped=True, ms=0, reason=None, status="-")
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


def check_node(node, timeout, template=None):
    results = [check_raw(node, timeout, template), check_release(node, timeout, template)]
    ok = any(r["ok"] and not r.get("skipped") for r in results)
    return dict(node=node, ok=ok, checks=results)


def load_nodes_from_mirrors(path, node_id):
    """返回 [{url, template}]；有 url_template 的节点必须按它拼，不能套默认模板"""
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    nodes = data.get("nodes") or []
    if node_id:
        nodes = [n for n in nodes if n.get("id") == node_id]
        if not nodes:
            sys.exit(f"mirrors.json 里没有 id={node_id}")
    out = []
    for n in nodes:
        url = n["url"]
        if not url.startswith("http"):
            url = "https://" + url
        out.append(dict(url=url.rstrip("/"), template=n.get("url_template")))
    return out


def main():
    ap = argparse.ArgumentParser(description="按契约自检 MirrorHub 节点")
    ap.add_argument("nodes", nargs="*", help="节点 URL，可给多个")
    ap.add_argument("--from", dest="from_file", help="从 mirrors.json 读节点（配合 --id）")
    ap.add_argument("--id", dest="node_id", help="只查某个节点 id")
    ap.add_argument("--timeout", type=int, default=10)
    ap.add_argument("--version", action="version", version="%(prog)s " + __version__)
    ap.add_argument("--json", action="store_true", help="输出 JSON")
    args = ap.parse_args()

    targets = [dict(url=t.rstrip("/"), template=None) for t in args.nodes]
    if args.from_file:
        targets += load_nodes_from_mirrors(args.from_file, args.node_id)
    if not targets:
        ap.error("至少给一个节点 URL，或用 --from mirrors.json")

    out = [check_node(t["url"], args.timeout, t["template"]) for t in targets]

    if args.json:
        print(json.dumps(out, ensure_ascii=False, indent=2))
    else:
        for item in out:
            print(f"{'PASS' if item['ok'] else 'FAIL'}  {item['node']}")
            for c in item["checks"]:
                if c.get("skipped"):
                    print(f"  [skip] {c['cap']:<7} 该节点不支持这种 URL 形态")
                    continue
                mark = "ok  " if c["ok"] else "fail"
                print(f"  [{mark}] {c['cap']:<7} http={c['status']:<4} {c['ms']:>4}ms"
                      + (f"  reason={c['reason']}" if c["reason"] else ""))
    return 0 if all(i["ok"] for i in out) else 1


if __name__ == "__main__":
    sys.exit(main())
