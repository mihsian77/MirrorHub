#!/usr/bin/env python3
"""反馈服务巡检：确认当前免登录中继入口、配置签名和写路径凭据长期可用。

写路径检查使用独立 HEALTH_CHECK_TOKEN 调用受保护的 /v1/health/feedback，
由服务端对各项目 token 做空标题探针（预期 GitHub 422，不创建 Issue）。
不创建或修改仓库数据；失败时默认推送飞书告警（配置 FEISHU_WEBHOOK 时），并以非 0 退出让 Actions 标红。
用法: python3 scripts/check_service_health.py [--base-url URL] [--no-notify] [--skip-write-check]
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
DEFAULT_EXPECTED_PROJECTS = ("mirrorhub", "emubox", "droiddeck-zh", "hoshigal", "moonlator")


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


def fetch(url, timeout=10, headers=None):
    """只读 GET，不跟随重定向；返回 (status, content_type, body_bytes, error)。"""
    req_headers = {"Accept": "application/json", "User-Agent": "MirrorHub-Service-Health/1.0"}
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, headers=req_headers, method="GET")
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


def _parse_expected_projects(values):
    if isinstance(values, str):
        raw = values.split(",")
    elif isinstance(values, (list, tuple)):
        raw = values
    else:
        raw = []
    seen = []
    for value in raw:
        project = str(value).strip().lower()
        if project and project not in seen:
            seen.append(project)
    return seen


def check_feedback_write_health(base_url, health_token, timeout=10, expected_projects=None):
    expected = _parse_expected_projects(expected_projects)
    token = (health_token or "").strip()
    if not token:
        return False, "HEALTH_CHECK_TOKEN 未配置"
    status, content_type, body, error = fetch(
        f"{base_url}/v1/health/feedback",
        timeout,
        headers={"Authorization": f"Bearer {token}"},
    )
    if error:
        return False, f"GET /v1/health/feedback 请求失败: {error}"
    if content_type != "application/json":
        return False, f"/v1/health/feedback Content-Type 为 {content_type or '空'}，预期 application/json"
    doc = _json_body(body)
    if status == 401:
        return False, "写路径健康检查鉴权失败（HEALTH_CHECK_TOKEN 不匹配）"
    if status == 200 and isinstance(doc, dict) and doc.get("ok") is True:
        projects = doc.get("projects")
        count = len(projects) if isinstance(projects, list) else 0
        if expected:
            states = {}
            if isinstance(projects, list):
                for item in projects:
                    if isinstance(item, dict) and isinstance(item.get("project"), str):
                        states[item["project"].strip().lower()] = item.get("ok") is True
            missing = [project for project in expected if project not in states]
            failed = [project for project in expected if project in states and not states[project]]
            problems = []
            if missing:
                problems.append("缺少预期项目: " + ", ".join(missing))
            if failed:
                problems.append("预期项目异常: " + ", ".join(failed))
            if problems:
                return False, "写路径健康检查" + "；".join(problems)
        return True, f"写路径凭据正常（{count} 个项目）"
    if isinstance(doc, dict):
        if doc.get("error") == "health_not_configured":
            return False, "服务端未配置 HEALTH_CHECK_TOKEN"
        if doc.get("error") == "relay_not_configured":
            return False, "中继项目配置或项目 token 缺失"
        projects = doc.get("projects")
        if isinstance(projects, list):
            failed = [
                f"{item.get('project', '?')}:{item.get('error', 'failed')}"
                for item in projects
                if not (isinstance(item, dict) and item.get("ok") is True)
            ]
            if failed:
                return False, "写路径凭据异常: " + ", ".join(failed)
    return False, f"/v1/health/feedback 返回 HTTP {status}，写路径健康检查未通过"


def run_checks(base_url, timeout=10, public_key_b64=None, attempts=2, health_token="", check_write=True, expected_projects=None):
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
        if check_write:
            checks.append(
                (
                    "feedback_write_health",
                    check_feedback_write_health(base_url, health_token, timeout, expected_projects),
                )
            )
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
    ap.add_argument("--skip-write-check", action="store_true", help="跳过写路径凭据检查（仅本地调试）")
    ap.add_argument(
        "--expected-projects",
        default=",".join(DEFAULT_EXPECTED_PROJECTS),
        help="写路径检查要求存在的项目标识，逗号分隔",
    )
    args = ap.parse_args(argv)

    base_url = args.base_url or default_base_url()
    health_token = os.environ.get("HEALTH_CHECK_TOKEN", "")
    results = run_checks(
        base_url,
        timeout=args.timeout,
        health_token=health_token,
        check_write=not args.skip_write_check,
        expected_projects=args.expected_projects,
    )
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