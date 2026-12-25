#!/usr/bin/env python3
"""MirrorHub 节点测速脚本
测试所有节点的延迟和可用性，输出结果到 test-results.json
"""
import json
import os
import re
import socket
import sys
import time
import urllib.request
import urllib.error
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone

# 巡检脚本入口，避免 pytest 把模块里的 test_node 当成测试用例收集
__test__ = False

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from layout import data_path
from jsonio import save_json

NODES_FILE = data_path("nodes.json")
PENDING_FILE = data_path("pending.json")
OUTPUT_FILE = data_path("test-results.json")

# 测试样本：必须校验内容，只认 HTTP 200 会把落地页/软 404 当成可用节点。
# raw 样本是个十几字节的小文件，足够逐字比对，也顺带卡住"响应体里夹带这句英文"的落地页。
TEST_RAW_URL = "https://raw.githubusercontent.com/octocat/Hello-World/master/README"
DEFAULT_TEST_RELEASE_URL = "https://github.com/cli/cli/releases/download/v2.108.0/gh_2.108.0_checksums.txt"
# 可用 MIRRORHUB_TEST_RELEASE_URL 覆盖为其他版本的 gh_*_checksums.txt
TEST_RELEASE_URL = os.environ.get("MIRRORHUB_TEST_RELEASE_URL", DEFAULT_TEST_RELEASE_URL)
DEFAULT_TEST_RELEASE_ASSET_URL = "https://github.com/cli/cli/releases/download/v2.108.0/gh_2.108.0_linux_amd64.tar.gz"
DEFAULT_TEST_RELEASE_ASSET_BYTES = 15_257_291
TEST_RELEASE_ASSET_URL = os.environ.get("MIRRORHUB_TEST_RELEASE_ASSET_URL", DEFAULT_TEST_RELEASE_ASSET_URL)
TEST_RELEASE_ASSET_BYTES = int(os.environ.get("MIRRORHUB_TEST_RELEASE_ASSET_BYTES", DEFAULT_TEST_RELEASE_ASSET_BYTES))
TEST_API_URL = "https://api.github.com/rate_limit"
VERIFY_BYTES = 2048  # 只需覆盖样本文件开头，读太多会被慢速站点拖到超时

# Range 校验样本：固定 commit 和文件大小，专门识别 206 正常但总长胡写的代理。
# 完整文件 726660 字节，实测常见伪 Range 会把总长写成 172164。
RANGE_SAMPLE_URL = "https://raw.githubusercontent.com/torvalds/linux/v6.6/MAINTAINERS"
RANGE_SAMPLE_TOTAL = 726660
RANGE_BYTES = 512 * 1024
RANGE_TIMEOUT = 15


def release_expect(url: str) -> dict:
    """从 gh_<version>_checksums.txt 样本地址推导校验规则。"""
    match = re.search(r"/gh_([^/]+)_checksums\.txt$", url)
    version = match.group(1) if match else "2.108.0"
    return {"kind": "checksums",
            "require": [f"gh_{version}_linux_amd64.tar.gz"],
            "min_hash_lines": 2, "max_len": 65536}


# 校验规则（结构化，不再用裸子串）
RAW_EXPECT = {"kind": "exact", "text": "Hello World!", "max_len": 64}
RELEASE_EXPECT = release_expect(TEST_RELEASE_URL)
CLONE_EXPECT = {"kind": "gitrefs", "max_len": 262144}
API_EXPECT = {"kind": "json", "require": ["\"rate\"", "\"resources\""], "max_len": 16384}

CAP_RAW = "raw"
CAP_RELEASE = "release"
CAP_CLONE = "clone"
CAP_API = "api"

# 带宽测速样本（Linux 仓库稳定大文件，经代理下载累计字节测 MB/s）
BANDWIDTH_SAMPLES = [
    "https://raw.githubusercontent.com/torvalds/linux/master/README",
    "https://raw.githubusercontent.com/torvalds/linux/master/MAINTAINERS",
]
BANDWIDTH_MAX_BYTES = 512 * 1024  # 最多下载 512KB 计时
BANDWIDTH_TIMEOUT = 15

TIMEOUT = 10  # 秒
MAX_WORKERS = 15
# pending 存量可能上百，每轮全测会挤掉正式节点的测速预算；按入队时间先进先出，最老的优先
MAX_PENDING_PER_RUN = 60

# 使用系统默认 TLS 校验：关闭证书校验会让中间人伪造样本内容把节点刷成 verified


def build_test_urls(node: dict, category: str) -> list:
    """返回 [(测试 URL, 校验规则, 能力标签)] 列表。

    校验规则为 None 表示该形态没法做内容校验（如网页镜像），只能凭 HTTP 状态判定，
    这类结果一律标记 verified=False，不进入对外榜单。
    """
    url = node["url"]
    template = node.get("url_template")

    if category == "cdn_raw":
        if template:
            return [(template.format(node_url=url, owner="octocat", repo="Hello-World",
                                     ref="master", path="README"), RAW_EXPECT, CAP_RAW)]
        return [(f"{url}/gh/octocat/Hello-World@master/README", RAW_EXPECT, CAP_RAW)]

    if category == "clone_specialized":
        if template:
            base = template.format(node_url=url, owner="octocat", repo="Hello-World")
            return [(base.replace(".git", ".git/info/refs?service=git-upload-pack"), CLONE_EXPECT, CAP_CLONE)]
        return [(f"{url}/github.com/octocat/Hello-World.git/info/refs?service=git-upload-pack", CLONE_EXPECT, CAP_CLONE)]

    if category == "web_mirror":
        return [(url, None, None)]

    # 通用代理：raw 优先、release 兜底，两者都做内容校验
    if template:
        if "{github_url}" in template:
            return [
                (template.format(node_url=url, github_url=TEST_RAW_URL), RAW_EXPECT, CAP_RAW),
                (template.format(node_url=url, github_url=TEST_RELEASE_URL), RELEASE_EXPECT, CAP_RELEASE),
            ]
        if "{path}" in template:
            return [(template.format(node_url=url, path="octocat/Hello-World/master/README"), RAW_EXPECT, CAP_RAW)]
    return [
        (f"{url}/{TEST_RAW_URL}", RAW_EXPECT, CAP_RAW),
        (f"{url}/{TEST_RELEASE_URL}", RELEASE_EXPECT, CAP_RELEASE),
    ]


def build_sample_url(node: dict, category: str, sample_url: str,
                     owner: str = "torvalds", repo: str = "linux",
                     ref: str = "v6.6", path: str = "MAINTAINERS") -> str:
    """按节点模板拼任意固定样本的地址；拼不出返回空串。"""
    url = node.get("url", "").rstrip("/")
    template = node.get("url_template")
    if template and template.startswith("https://{node_url}"):
        url = re.sub(r"^https?://", "", url)
    if category == "cdn_raw":
        if template:
            return template.format(node_url=url, owner=owner, repo=repo, ref=ref, path=path)
        return f"{url}/gh/{owner}/{repo}@{ref}/{path}"
    if template:
        if "{github_url}" in template:
            return template.format(node_url=url, github_url=sample_url)
        return ""
    return f"{url}/{sample_url}"


def _range_probe(url: str, expected_end: int, expected_total: int) -> tuple:
    """请求固定 Range 并核对 Content-Range 与实读字节。

    返回 (ok, reason)：
    - 206 且 Start/End/Total 完全匹配、实读字节数一致，才 ok=True
    - 200 / 416 / 405 / 501 视为节点不支持 Range（仍可单流下载）
    - 其余 206 总长或区间不对、截断、HTML 一律判坏 Range
    """
    if not url:
        return False, "build_failed"
    expected_bytes = expected_end + 1
    try:
        req = urllib.request.Request(url, headers={
            "User-Agent": "MirrorHub-HealthCheck/1.0",
            "Accept": "*/*",
            "Accept-Encoding": "identity",
            "Range": f"bytes=0-{expected_end}",
        })
        resp = urllib.request.urlopen(req, timeout=RANGE_TIMEOUT)
        status = resp.status
        if status == 200:
            resp.close()
            return False, "range_unsupported"
        if status != 206:
            resp.close()
            return False, f"range_http_{status}"
        content_range = (resp.getheader("Content-Range") or "").strip()
        m = re.match(r"bytes (\d+)-(\d+)/(\d+|\*)", content_range)
        if not m:
            resp.close()
            return False, "bad_content_range"
        start, end = int(m.group(1)), int(m.group(2))
        total = None if m.group(3) == "*" else int(m.group(3))
        if start != 0 or end != expected_end or total != expected_total:
            resp.close()
            return False, "bad_content_range"
        read = 0
        head = bytearray()
        while read < expected_bytes:
            chunk = resp.read(min(65536, expected_bytes - read))
            if not chunk:
                break
            if len(head) < 512:
                head.extend(chunk[:512 - len(head)])
            read += len(chunk)
        resp.close()
        if read != expected_bytes:
            return False, "range_short"
        if expected_bytes >= 512:
            text = bytes(head).decode("utf-8", errors="ignore").lower()
            if "<html" in text or "<!doctype" in text or "<head" in text or "<body" in text:
                return False, "range_content_mismatch"
        return True, None
    except urllib.error.HTTPError as e:
        code = e.code
        e.close()
        if code in (405, 416, 501):
            return False, "range_unsupported"
        return False, f"range_http_{code}"
    except (socket.timeout, TimeoutError):
        return False, "range_timeout"
    except Exception:
        return False, "range_net_error"


def check_ranges(node: dict, category: str, capabilities: list) -> dict:
    """对已通过内容校验的节点补测 raw 和 release 两种 Range 路径。"""
    raw_ok = raw_err = None
    release_ok = release_err = None
    if CAP_RAW in capabilities:
        raw_ok, raw_err = _range_probe(
            build_sample_url(node, category, RANGE_SAMPLE_URL),
            RANGE_BYTES - 1, RANGE_SAMPLE_TOTAL,
        )
    if CAP_RELEASE in capabilities and category == "universal_proxy":
        release_ok, release_err = _range_probe(
            build_sample_url(node, category, TEST_RELEASE_ASSET_URL),
            0, TEST_RELEASE_ASSET_BYTES,
        )
    if raw_ok is not None:
        range_ok, range_error = raw_ok, raw_err
    else:
        range_ok, range_error = release_ok, release_err
    return {
        "range_ok": range_ok,
        "range_error": range_error,
        "release_range_ok": release_ok,
        "release_range_error": release_err,
    }


def _is_html(text: str) -> bool:
    head = text[:300].lstrip().lower()
    return head.startswith("<!doctype") or head.startswith("<html") or "<html" in head or "<svg" in head


def _verify(body: bytes, expect: dict) -> tuple:
    """按规则校验响应体，返回 (ok, reason)。

    exact    : 样本是十几字节的已知文件，去掉首尾空白后必须完全相等，且长度有上界
    checksums: checksums 文件必须有多行 `sha256 文件名`，并含目标文件名
    gitrefs  : 必须是 git smart-http 的 info/refs 广告，不是网页
    json     : 必须是 JSON 对象且含关键字段
    """
    if len(body) > expect.get("max_len", 65536):
        return False, "content_mismatch"
    text = body.decode("utf-8", errors="ignore")
    kind = expect["kind"]

    if kind == "exact":
        return (True, None) if text.strip() == expect["text"] else (False, "content_mismatch")

    if kind == "gitrefs":
        head = text[:64]
        if "service=git-upload-pack" in head and not _is_html(text):
            return True, None
        return False, "html_landing" if _is_html(text) else "content_mismatch"

    if _is_html(text):
        return False, "html_landing"

    if kind == "checksums":
        lines = [ln.strip() for ln in text.splitlines() if ln.strip()]
        hash_lines = [ln for ln in lines if re.match(r"^[0-9a-fA-F]{64}\s+\S+", ln)]
        miss = [m for m in expect.get("require", []) if m not in text]
        if len(hash_lines) >= expect.get("min_hash_lines", 1) and not miss:
            return True, None
        return False, "content_mismatch"

    if kind == "json":
        if text.lstrip().startswith("{") and all(k in text for k in expect.get("require", [])):
            return True, None
        return False, "content_mismatch"

    return False, "content_mismatch"


def _try_url(test_url: str, expect: dict = None) -> tuple:
    """请求一个 URL 并按规则校验响应内容。

    返回 (ok, latency_ms, http_status, error, verified, reason)
    只有 HTTP 正常且内容校验通过才算 verified=True。
    """
    start = time.time()
    try:
        req = urllib.request.Request(test_url, headers={
            "User-Agent": "MirrorHub-HealthCheck/1.0",
            "Accept": "*/*"
        })
        resp = urllib.request.urlopen(req, timeout=TIMEOUT)
        body = resp.read(expect.get("max_len", VERIFY_BYTES) if expect else VERIFY_BYTES)
        elapsed = (time.time() - start) * 1000
        status = resp.status
        resp.close()
    except urllib.error.HTTPError as e:
        return (False, round((time.time() - start) * 1000), e.code, f"HTTP {e.code}", False, "http_error")
    except Exception as e:
        return (False, None, None, str(e)[:100], False, "net_error")

    if status not in (200, 206):
        return (False, round(elapsed), status, f"HTTP {status}", False, "http_error")

    if expect is None:
        # 无法校验内容的形态：HTTP 通了也不算 verified
        return (True, round(elapsed), status, None, False, "no_marker")

    ok, reason = _verify(body, expect)
    if ok:
        return (True, round(elapsed), status, None, True, "verified")
    err = "内容不是目标文件(返回 HTML/图片)" if reason == "html_landing" else "内容与目标文件不符"
    return (False, round(elapsed), status, err, False, reason)


def _probe_capabilities(node: dict) -> list:
    """对已通过校验的节点，补测 clone / api 两类能力。

    只在 verified 节点上跑，数量有限，不会拖慢整体。
    """
    url = node["url"]
    template = node.get("url_template")
    if template and "{github_url}" not in template:
        return []  # 固定路径模板的节点撑不起通用 URL 形态
    caps = []
    if template:
        clone_url = template.format(node_url=url, github_url="https://github.com/octocat/Hello-World.git")
        clone_url = clone_url.rstrip("/") + "/info/refs?service=git-upload-pack"
        api_url = template.format(node_url=url, github_url=TEST_API_URL)
    else:
        clone_url = f"{url}/https://github.com/octocat/Hello-World.git/info/refs?service=git-upload-pack"
        api_url = f"{url}/{TEST_API_URL}"
    for cap, u, exp in ((CAP_CLONE, clone_url, CLONE_EXPECT), (CAP_API, api_url, API_EXPECT)):
        try:
            ok, _, _, _, verified, _ = _try_url(u, exp)
            if ok and verified:
                caps.append(cap)
        except Exception:
            pass
    return caps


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
            resp = urllib.request.urlopen(req, timeout=BANDWIDTH_TIMEOUT)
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


def _exception_result(node_id: str, category: str, exc: Exception) -> dict:
    """单节点测试抛出异常时的兜底结果：按离线记，别让整轮巡检跟着挂"""
    return {
        "id": node_id,
        "category": category,
        "test_url": None,
        "test_urls": [],
        "capabilities": [],
        "status": "offline",
        "verified": False,
        "latency_ms": None,
        "http_status": None,
        "error": f"test_error: {str(exc)[:90]}",
        "fail_reason": "exception",
        "succeeded_url": None,
        "bandwidth_mbps": None,
        "range_ok": None,
        "range_error": None,
        "release_range_ok": None,
        "release_range_error": None,
    }


def test_node(node_id: str, node: dict, category: str) -> dict:
    """单节点测试入口，异常一律转成离线结果"""
    try:
        return _test_node(node_id, node, category)
    except Exception as e:
        print(f"  ⚠️ {node_id} 测试异常，按离线处理: {e}")
        return _exception_result(node_id, category, e)


def _test_node(node_id: str, node: dict, category: str) -> dict:
    """测试单个节点：任一测试 URL 内容校验通过即判 online 且 verified"""
    pairs = build_test_urls(node, category)
    result = {
        "id": node_id,
        "category": category,
        "test_url": pairs[0][0],
        "test_urls": [u for u, _, _ in pairs],
        "capabilities": [],
        "status": "unknown",
        "verified": False,
        "latency_ms": None,
        "http_status": None,
        "error": None,
        "fail_reason": None,
        "succeeded_url": None,
        "bandwidth_mbps": None,
        "range_ok": None,
        "range_error": None,
        "release_range_ok": None,
        "release_range_error": None,
    }

    best_latency = None
    last_error = None
    last_reason = None

    for test_url, expect, cap in pairs:
        ok, latency, http_status, error, verified, reason = _try_url(test_url, expect)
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
            if verified and cap and cap not in result["capabilities"]:
                result["capabilities"].append(cap)
        else:
            last_error = f"{error} [{reason}]" if error else reason
            last_reason = reason

    if result["status"] != "online":
        result["status"] = "offline"
        result["error"] = last_error
        result["fail_reason"] = last_reason
        result["verified"] = False
    else:
        # 已校验节点补测 clone / api，给下游一份能力矩阵
        for cap in _probe_capabilities(node):
            if cap not in result["capabilities"]:
                result["capabilities"].append(cap)
        # Range 校验放在内容校验之后：只测确认可用的节点，避免给坏站送大样本
        result.update(check_ranges(node, category, result["capabilities"]))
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
        pending_nodes = pending.get("nodes", [])
        if len(pending_nodes) > MAX_PENDING_PER_RUN:
            pending_nodes = sorted(pending_nodes, key=lambda n: n.get("added_at") or "")[:MAX_PENDING_PER_RUN]
            print(f"pending 共 {len(pending.get('nodes', []))} 个，本轮只测最早入队的 {MAX_PENDING_PER_RUN} 个")
        for node in pending_nodes:
            all_nodes.append((node["id"], node, node.get("category", "universal_proxy")))

    print(f"开始测速，共 {len(all_nodes)} 个节点，并发 {MAX_WORKERS}...")

    results = []
    with ThreadPoolExecutor(max_workers=MAX_WORKERS) as executor:
        futures = {executor.submit(test_node, nid, node, cat): (nid, cat) for nid, node, cat in all_nodes}
        for future in as_completed(futures):
            nid, cat = futures[future]
            try:
                result = future.result()
            except Exception as e:
                result = _exception_result(nid, cat, e)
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

    save_json(OUTPUT_FILE, output)

    print(f"\n测速完成：✅ 通过校验 {verified}，⚠️ 仅 HTTP 通 {online - verified}，"
          f"🚫 内容不符被拒 {rejected}，❌ 离线 {offline}")
    print(f"结果已保存到 {OUTPUT_FILE}")


if __name__ == "__main__":
    main()
