#!/usr/bin/env python3
"""MirrorHub 节点测速脚本
测试所有节点的延迟和可用性，输出结果到 test-results.json
"""
import json
import os
import sys
import time
import urllib.request
import urllib.error
import ssl
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = os.path.join(HERE, "..", "nodes.json")
PENDING_FILE = os.path.join(HERE, "..", "pending.json")
OUTPUT_FILE = os.path.join(HERE, "..", "test-results.json")

# 测试样本：必须逐字校验内容，只认 HTTP 200 会把落地页/软 404 当成可用节点
TEST_RAW_URL = "https://raw.githubusercontent.com/octocat/Hello-World/master/README"
RAW_MARKER = "Hello World!"
TEST_RELEASE_URL = "https://github.com/cli/cli/releases/download/v2.0.0/gh_2.0.0_checksums.txt"
RELEASE_MARKER = "gh_2.0.0_linux_amd64.tar.gz"
CLONE_MARKER = "service=git-upload-pack"
VERIFY_BYTES = 2048  # 只需覆盖样本文件开头，读太多会被慢速站点拖到超时

# 带宽测速样本（Linux 仓库稳定大文件，经代理下载累计字节测 MB/s）
BANDWIDTH_SAMPLES = [
    "https://raw.githubusercontent.com/torvalds/linux/master/README",
    "https://raw.githubusercontent.com/torvalds/linux/master/MAINTAINERS",
]
BANDWIDTH_MAX_BYTES = 512 * 1024  # 最多下载 512KB 计时
BANDWIDTH_TIMEOUT = 15

TIMEOUT = 10  # 秒
MAX_WORKERS = 15

# 忽略 SSL 证书错误（部分公益节点证书有问题）
ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE


def build_test_urls(node: dict, category: str) -> list:
    """返回 [(测试 URL, 期望内容标记)] 列表。

    标记为 None 表示该形态没法做内容校验（如网页镜像），只能凭 HTTP 状态判定，
    这类结果一律标记 verified=False，不进入对外榜单。
    """
    url = node["url"]
    template = node.get("url_template")

    if category == "cdn_raw":
        if template:
            return [(template.format(node_url=url, owner="octocat", repo="Hello-World",
                                     ref="master", path="README"), RAW_MARKER)]
        return [(f"{url}/gh/octocat/Hello-World@master/README", RAW_MARKER)]

    if category == "clone_specialized":
        if template:
            base = template.format(node_url=url, owner="octocat", repo="Hello-World")
            return [(base.replace(".git", ".git/info/refs?service=git-upload-pack"), CLONE_MARKER)]
        return [(f"{url}/github.com/octocat/Hello-World.git/info/refs?service=git-upload-pack", CLONE_MARKER)]

    if category == "web_mirror":
        return [(url, None)]

    # 通用代理：raw 优先、release 兜底，两者都做内容校验
    if template:
        if "{github_url}" in template:
            return [
                (template.format(node_url=url, github_url=TEST_RAW_URL), RAW_MARKER),
                (template.format(node_url=url, github_url=TEST_RELEASE_URL), RELEASE_MARKER),
            ]
        if "{path}" in template:
            return [(template.format(node_url=url, path="octocat/Hello-World/master/README"), RAW_MARKER)]
    return [
        (f"{url}/{TEST_RAW_URL}", RAW_MARKER),
        (f"{url}/{TEST_RELEASE_URL}", RELEASE_MARKER),
    ]


def _try_url(test_url: str, marker: str = None) -> tuple:
    """请求一个 URL 并校验响应内容。

    返回 (ok, latency_ms, http_status, error, verified, reason)
    只有 HTTP 正常且响应体包含 marker 才算 verified=True。
    """
    start = time.time()
    try:
        req = urllib.request.Request(test_url, headers={
            "User-Agent": "MirrorHub-HealthCheck/1.0",
            "Accept": "*/*"
        })
        resp = urllib.request.urlopen(req, timeout=TIMEOUT, context=ctx)
        body = resp.read(VERIFY_BYTES)
        elapsed = (time.time() - start) * 1000
        status = resp.status
        resp.close()
    except urllib.error.HTTPError as e:
        return (False, round((time.time() - start) * 1000), e.code, f"HTTP {e.code}", False, "http_error")
    except Exception as e:
        return (False, None, None, str(e)[:100], False, "net_error")

    if status not in (200, 206):
        return (False, round(elapsed), status, f"HTTP {status}", False, "http_error")

    if marker is None:
        # 无法校验内容的形态：HTTP 通了也不算 verified
        return (True, round(elapsed), status, None, False, "no_marker")

    text = body.decode("utf-8", errors="ignore")
    if marker in text:
        return (True, round(elapsed), status, None, True, "verified")

    head = text[:300].lower()
    if "<html" in head or "<!doctype" in head or "<svg" in head:
        return (False, round(elapsed), status, "内容不是目标文件(返回 HTML/图片)", False, "html_landing")
    return (False, round(elapsed), status, "内容与目标文件不符", False, "content_mismatch")


def measure_bandwidth(proxy_url: str, category: str, template: str = None) -> float:
    """经代理下载样本文件测带宽，返回 MB/s。

    顺序下载样本直到累计 512KB 或文件读尽，计时算吞吐。
    有 url_template 的节点按模板拼接，避免 jsDelivr 这类需要固定路径格式的节点测不出。
    """
    if category in ("web_mirror", "clone_specialized"):
        return None
    if os.environ.get("BANDWIDTH_TEST", "1") == "0":
        return None
    total_bytes = 0
    start = time.time()
    for sample in BANDWIDTH_SAMPLES:
        if total_bytes >= BANDWIDTH_MAX_BYTES:
            break
        if template and "{github_url}" in template:
            test_url = template.format(node_url=proxy_url, github_url=sample)
        elif template:
            break
        else:
            test_url = f"{proxy_url.rstrip('/')}/{sample}"
        try:
            req = urllib.request.Request(test_url, headers={
                "User-Agent": "MirrorHub-HealthCheck/1.0",
                "Accept": "*/*",
            })
            resp = urllib.request.urlopen(req, timeout=BANDWIDTH_TIMEOUT, context=ctx)
            remaining = BANDWIDTH_MAX_BYTES - total_bytes
            while remaining > 0:
                chunk = resp.read(min(65536, remaining))
                if not chunk:
                    break
                total_bytes += len(chunk)
                remaining -= len(chunk)
            resp.close()
        except Exception:
            break
    elapsed = time.time() - start
    if total_bytes < 8192 or elapsed <= 0:
        return None
    return round(total_bytes / 1024 / 1024 / elapsed, 2)


def test_node(node_id: str, node: dict, category: str) -> dict:
    """测试单个节点：任一测试 URL 内容校验通过即判 online 且 verified"""
    pairs = build_test_urls(node, category)
    result = {
        "id": node_id,
        "category": category,
        "test_url": pairs[0][0],
        "test_urls": [u for u, _ in pairs],
        "status": "unknown",
        "verified": False,
        "latency_ms": None,
        "http_status": None,
        "error": None,
        "fail_reason": None,
        "succeeded_url": None,
        "bandwidth_mbps": None,
    }

    best_latency = None
    last_error = None
    last_reason = None

    for test_url, marker in pairs:
        ok, latency, http_status, error, verified, reason = _try_url(test_url, marker)
        if ok:
            if best_latency is None or (latency is not None and latency < best_latency):
                best_latency = latency
                result["latency_ms"] = latency
                result["http_status"] = http_status
                result["test_url"] = test_url
                result["succeeded_url"] = test_url
                result["verified"] = verified
                result["fail_reason"] = None
            result["status"] = "online"
            result["error"] = None
        else:
            last_error = f"{error} [{reason}]" if error else reason
            last_reason = reason

    if result["status"] != "online":
        result["status"] = "offline"
        result["error"] = last_error
        result["fail_reason"] = last_reason
        result["verified"] = False
    else:
        # 在线节点追加带宽测速
        result["bandwidth_mbps"] = measure_bandwidth(
            node["url"], category, node.get("url_template")
        )

    return result


def main():
    # 读取节点
    with open(NODES_FILE, "r", encoding="utf-8") as f:
        config = json.load(f)

    # 收集所有节点
    all_nodes = []
    for cat_name, cat_data in config["categories"].items():
        for node in cat_data["nodes"]:
            all_nodes.append((node["id"], node, cat_name))

    # 读取 pending 节点
    if os.path.exists(PENDING_FILE):
        with open(PENDING_FILE, "r", encoding="utf-8") as f:
            pending = json.load(f)
        for node in pending.get("nodes", []):
            all_nodes.append((node["id"], node, node.get("category", "universal_proxy")))

    print(f"开始测速，共 {len(all_nodes)} 个节点，并发 {MAX_WORKERS}...")

    results = []
    with ThreadPoolExecutor(max_workers=MAX_WORKERS) as executor:
        futures = {executor.submit(test_node, nid, node, cat): nid for nid, node, cat in all_nodes}
        for future in as_completed(futures):
            result = future.result()
            results.append(result)
            if result["status"] == "online" and result["verified"]:
                icon = "✅"
            elif result["status"] == "online":
                icon = "⚠️"  # 通了但没校验通过（网页镜像类）
            else:
                icon = "❌"
            latency = f"{result['latency_ms']}ms" if result['latency_ms'] else "timeout"
            print(f"  {icon} {result['id']}: {latency}")

    # 统计
    online = sum(1 for r in results if r["status"] == "online")
    verified = sum(1 for r in results if r["status"] == "online" and r["verified"])
    rejected = sum(1 for r in results if r.get("fail_reason") in ("html_landing", "content_mismatch"))
    offline = sum(1 for r in results if r["status"] == "offline")

    output = {
        "checked_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "summary": {
            "total": len(results),
            "online": online,
            "verified": verified,
            "rejected_content": rejected,
            "offline": offline
        },
        "results": results
    }

    with open(OUTPUT_FILE, "w", encoding="utf-8") as f:
        json.dump(output, f, ensure_ascii=False, indent=2)

    print(f"\n测速完成：✅ 通过校验 {verified}，⚠️ 仅 HTTP 通 {online - verified}，"
          f"🚫 内容不符被拒 {rejected}，❌ 离线 {offline}")
    print(f"结果已保存到 {OUTPUT_FILE}")


if __name__ == "__main__":
    main()
