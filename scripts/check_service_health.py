#!/usr/bin/env python3
"""反馈服务巡检：确认当前匿名中继入口和配置签名长期可用。

只做只读 GET 请求，不创建 Issue、不修改仓库数据：
1. GET /v1/feedback 必须返回 405 JSON，证明 Netlify Function 已执行且未被登录保护拦截；
2. GET /v1/config/feedback.json 与 /v1/config/feedback.sig 必须匹配并通过 Ed25519 验签。

失败时默认推送飞书告警（配置 FEISHU_WEBHOOK 时），并以非 0 退出让 Actions 标红。
用法: python3 scripts/check_service_health.py [--base-url URL] [--no-notify]
"""
import argparse
import base64
import json
import os
import sys
import time
import urllib.error
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from layout import legacy_path, load_platform  # noqa: E402
from notify_feishu import send_feishu  # noqa: E402

FEEDBACK_FILE = legacy_path("feedback.json")


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def default_base_url():
    try:
        with open(FEEDBACK_FILE, "r", encoding="utf-8") as f:
            doc = json.load(f)
        urls = doc.get("relay_urls") if isinstance(doc, dict) else None
        if isinstance(urls, list) and urls and isinstance(urls[0], str):
            return urls[0].strip().rstrip("/")
    except Exception:
        pass
    return ""


def fetch(url, timeout=10):
    """只读 GET，不跟随重定向；返回 (status, content_type, body_bytes, error)。"""
    req = urllib.request.Request(
        url,
        headers={"Accept": "application/json", "User-Agent": "MirrorHub-Service-Health/1.0"},
        method="GET",
    )
    opener = urllib.request.build_opener(_NoRedirect)
    try:
        with opener.open(req, timeout=timeout) as resp:
            return (
                resp.status,
                (resp.headers.get("Content-Type") or "").split(";")[0].strip().lower(),
                resp.read(256 * 1024),
                "",
            )
    except urllib.error.HTTPError as e:
        try:
            body = e.read(256 * 1024)
        except Exception:
            body = b""
        return e.code, (e.headers.get("Content-Type") or "").split(";")[0].strip().lower(), body, ""
    except Exception as e:
        return 0, "", b"", str(e)


def _json_body(body):
    try:
        return json.loads(body.decode("utf-8"))
    except Exception:
        return None


def _public_key():
    platform = load_platform("github")
    value = (platform.get("data_signing") or {}).get("public_key") or ""
    return value.strip()


def check_feedback_route(base_url, timeout=10):
    status, content_type, body, error = fetch(f"{base_url}/v1/feedback", timeout)
    if error:
        return False, f"GET /v1/feedback 请求失败: {error}"
    if status != 405:
        hint = "（可能被访问保护/重定向拦截）" if status in (301, 302, 401, 403) else ""
        return False, f"GET /v1/feedback 返回 HTTP {status}，预期 405{hint}"
    if content_type != "application/json":
        return False, f"GET /v1/feedback Content-Type 为 {content_type or '空'}，预期 application/json"
    doc = _json_body(body)
    if not isinstance(doc, dict) or doc.get("ok") is not False or doc.get("error") != "method_not_allowed":
        return False, "GET /v1/feedback 返回体不是预期的 method_not_allowed JSON"
    return True, "入口 405 JSON 正常"


def check_feedback_config(base_url, timeout=10, public_key_b64=None):
    cfg_url = f"{base_url}/v1/config/feedback.json"
    sig_url = f"{base_url}/v1/config/feedback.sig"
    status, _, cfg_raw, error = fetch(cfg_url, timeout)
    if error:
        return False, f"GET /v1/config/feedback.json 请求失败: {error}"
    if status != 200:
        return False, f"GET /v1/config/feedback.json 返回 HTTP {status}"
    sig_status, _, sig_raw, sig_error = fetch(sig_url, timeout)
    if sig_error:
        return False, f"GET /v1/config/feedback.sig 请求失败: {sig_error}"
    if sig_status != 200:
        return False, f"GET /v1/config/feedback.sig 返回 HTTP {sig_status}"
    doc = _json_body(cfg_raw)
    if not isinstance(doc, dict):
        return False, "远端 feedback.json 不是合法 JSON 对象"
    urls = doc.get("relay_urls")
    if not isinstance(urls, list) or not urls or not all(
        isinstance(u, str) and u.startswith("https://") for u in urls
    ):
        return False, "远端 feedback.json 的 relay_urls 为空或格式错误"

    key_b64 = (public_key_b64 or _public_key()).strip()
    try:
        sig = base64.b64decode(sig_raw.decode("utf-8").strip(), validate=True)
        pub = base64.b64decode(key_b64, validate=True)
        if len(sig) != 64 or len(pub) != 32:
            return False, "feedback.sig 或公钥长度错误"
        from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

        Ed25519PublicKey.from_public_bytes(pub).verify(sig, cfg_raw)
    except Exception as e:
        return False, f"feedback.json 签名校验失败: {e}"
    return True, f"配置与签名正常（中继 {len(urls)} 个）"


def run_checks(base_url, timeout=10, public_key_b64=None, attempts=2):
    base_url = base_url.strip().rstrip("/")
    if not base_url:
        return [("base_url", False, "未配置中继地址，无法巡检")]
    attempts = max(1, attempts)
    results = []
    for attempt in range(attempts):
        checks = [
            ("feedback_route", check_feedback_route(base_url, timeout)),
            ("feedback_config", check_feedback_config(base_url, timeout, public_key_b64)),
        ]
        results = [(name, ok, detail) for name, (ok, detail) in checks]
        if all(ok for _, ok, _ in results):
            break
        if attempt + 1 < attempts:
            time.sleep(1)
    return results


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--base-url", default="", help="巡检的服务根地址，默认取 feedback.json 的第一个中继")
    ap.add_argument("--timeout", type=float, default=10)
    ap.add_argument("--no-notify", action="store_true", help="只打印结果，不推送飞书")
    args = ap.parse_args(argv)

    base_url = args.base_url or default_base_url()
    results = run_checks(base_url, timeout=args.timeout)
    failed = [(name, detail) for name, ok, detail in results if not ok]
    for name, ok, detail in results:
        print(f"[{'OK' if ok else 'FAIL'}] {name}: {detail}")
    if not failed:
        print("反馈服务巡检通过")
        return 0

    print(f"反馈服务巡检失败：{len(failed)} 项异常")
    if not args.no_notify:
        lines = [f"服务地址: {base_url}"] if base_url else []
        lines.extend(f"- {name}: {detail}" for name, detail in failed)
        lines.append("客户端仍保留复制内容/系统分享兜底；请检查 Netlify 站点、函数部署与环境变量。")
        server = os.environ.get("GITHUB_SERVER_URL", "")
        repo = os.environ.get("GITHUB_REPOSITORY", "")
        run_id = os.environ.get("GITHUB_RUN_ID", "")
        if server and repo and run_id:
            lines.append(f"run: {server}/{repo}/actions/runs/{run_id}")
        send_feishu("[MirrorHub] 反馈服务异常", lines)
    return 1


if __name__ == "__main__":
    sys.exit(main())