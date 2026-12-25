#!/usr/bin/env python3
"""MirrorHub 配置校验脚本
检查 nodes.json / sources.json / pending.json 的格式正确性
"""
import base64
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from domain_utils import apex
from jsonio import load_json_strict
from layout import data_path, legacy_path, load_platform
from contract import URL_CONTRACT, SCHEMA_VERSION, is_contract_form
from health import public_health_fields

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = data_path("nodes.json")
SOURCES_FILE = data_path("sources.json")
PENDING_FILE = data_path("pending.json")
ACTIVE_FILE = data_path("active-nodes.json")
MIRRORS_FILE = data_path("mirrors.json")
INTEGRATION_DOC = os.path.join(HERE, "..", "docs", "integration.md")
STATUS_FILE = data_path("status.json")
GRAVEYARD_FILE = data_path("graveyard.json")
BOOTSTRAP_FILE = data_path("bootstrap.json")
FEEDBACK_FILE = legacy_path("feedback.json")
FEEDBACK_SIG_FILE = legacy_path("feedback.sig")
FEEDBACK_ASSET_FILE = os.path.join(HERE, "..", "client", "app", "src", "main", "assets", "feedback.json")
FEEDBACK_ASSET_SIG_FILE = os.path.join(HERE, "..", "client", "app", "src", "main", "assets", "feedback.sig")

REQUIRED_NODE_FIELDS = ["id", "name", "url", "supports"]
# url_template 的占位符按类别限定：测试脚本对每类只喂其中一部分，多写一个就 KeyError。
# 这里跟 test_nodes.build_test_urls 的实现对齐，改那边记得同步。
ALLOWED_TEMPLATE_FIELDS = {"node_url", "github_url", "owner", "repo", "ref", "path"}
TEMPLATE_FIELDS_BY_CATEGORY = {
    "universal_proxy": {"node_url", "github_url", "path"},
    "cdn_raw": {"node_url", "owner", "repo", "ref", "path"},
    "clone_specialized": {"node_url", "owner", "repo"},
}
VALID_CATEGORIES = ["universal_proxy", "web_mirror", "clone_specialized", "cdn_raw"]


HEALTH_FIELDS = ("last_verified_at", "verification_evidence", "success_rate", "checks_total", "failure_reasons",
                 "range_ok", "range_error", "release_range_ok", "release_range_error")


def validate_node_health(node, status_entry, label, errors):
    """节点体检字段与 status 同源；旧快照没带这些字段时跳过，保持兼容。"""
    expected = public_health_fields(status_entry or {})
    nid = node.get("id", "?")
    for field in HEALTH_FIELDS:
        if field in node and node.get(field) != expected.get(field):
            errors.append(f"{label} 节点 {nid} 的 {field} 与 status.json 不一致")


def validate_range_fields(entry, nid, errors):
    """status 节点的分段状态字段：布尔/空值，成功与错误原因不能并存。"""
    for key in ("range_ok", "release_range_ok"):
        val = entry.get(key)
        if val is not None and not isinstance(val, bool):
            errors.append(f"status 节点 {nid} 的 {key} 应为布尔或空: {val!r}")
    for ok_key, err_key in (("range_ok", "range_error"), ("release_range_ok", "release_range_error")):
        ok = entry.get(ok_key)
        err = entry.get(err_key)
        if err is not None and not isinstance(err, str):
            errors.append(f"status 节点 {nid} 的 {err_key} 应为字符串或空: {err!r}")
        if ok is False and not err:
            errors.append(f"status 节点 {nid} 的 {ok_key}=false 但缺少 {err_key}")
        if ok is True and err:
            errors.append(f"status 节点 {nid} 的 {ok_key}=true 却带有 {err_key}={err}")


def validate_layout(errors, warnings):
    """校验平台定义和根目录 v1 兼容副本；测试使用临时路径时由 main 跳过。"""
    print("校验平台定义与 v1 兼容层...")
    try:
        platform = load_platform("github")
    except Exception as e:
        errors.append(f"platforms/github/platform.json 解析失败: {e}")
        return

    for field in ("schema_version", "id", "name", "status", "domains",
                  "artifact_types", "url_contract", "search", "storage"):
        if field not in platform:
            errors.append(f"platform 缺少字段: {field}")
    if platform.get("id") != "github":
        errors.append(f"platform id 应为 github，实际: {platform.get('id')}")
    storage = platform.get("storage") or {}
    if storage.get("data_dir") != "data/github":
        errors.append(f"platform storage.data_dir 应为 data/github，实际: {storage.get('data_dir')}")

    legacy_files = storage.get("legacy_public_files") or []
    for name in legacy_files:
        canonical = data_path(name)
        legacy = legacy_path(name)
        if not os.path.exists(canonical):
            errors.append(f"平台数据缺失: data/github/{name}")
            continue
        if not os.path.exists(legacy):
            errors.append(f"v1 兼容文件缺失: {name}")
            continue
        with open(canonical, "rb") as cf, open(legacy, "rb") as lf:
            if cf.read() != lf.read():
                errors.append(f"v1 兼容文件与正式数据不一致: {name}")

    signing = platform.get("data_signing") or {}
    if signing.get("algorithm") != "ed25519":
        errors.append(f"platform data_signing.algorithm 应为 ed25519，实际: {signing.get('algorithm')}")
    pub = signing.get("public_key") or ""
    pub_bytes = b""
    try:
        pub_bytes = base64.b64decode(pub, validate=True)
        if len(pub_bytes) != 32:
            errors.append("platform data_signing.public_key 不是 32 字节 Ed25519 公钥")
            pub_bytes = b""
    except Exception:
        errors.append("platform data_signing.public_key 不是合法 Base64")
    sig_map = signing.get("signatures") or {}
    for data_name in ("active-nodes.json", "mirrors.json"):
        sig_name = sig_map.get(data_name)
        if not sig_name:
            errors.append(f"platform data_signing.signatures 缺少 {data_name} 对应项")
            continue
        sig_path = data_path(sig_name)
        if not os.path.exists(sig_path):
            errors.append(f"签名文件缺失: data/github/{sig_name}")
            continue
        try:
            with open(sig_path, encoding="utf-8") as f:
                raw_sig = base64.b64decode(f.read().strip(), validate=True)
        except Exception:
            errors.append(f"签名文件不是合法 Base64: {sig_name}")
            continue
        if len(raw_sig) != 64:
            errors.append(f"签名长度应为 64 字节: {sig_name}")
            continue
        if not pub_bytes:
            continue
        try:
            from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey
        except ImportError:
            continue
        try:
            with open(data_path(data_name), "rb") as f:
                Ed25519PublicKey.from_public_bytes(pub_bytes).verify(raw_sig, f.read())
        except Exception:
            errors.append(f"签名校验失败: {sig_name} 与 {data_name} 不匹配")
    print(f"  平台: {platform.get('id')}，兼容文件: {len(legacy_files)} 个，签名目标: {len(sig_map)} 个")


def validate_feedback(errors, warnings):
    """校验反馈中继配置及其客户端 assets 副本；有签名文件时用平台公钥验证。"""
    print("校验 feedback.json...")
    from urllib.parse import urlsplit

    try:
        with open(FEEDBACK_FILE, "rb") as f:
            raw = f.read()
        doc = load_json_strict(FEEDBACK_FILE)
    except FileNotFoundError:
        errors.append("feedback.json 不存在")
        return
    except Exception as e:
        errors.append(f"feedback.json 解析失败: {e}")
        return
    if not isinstance(doc, dict):
        errors.append("feedback.json 顶层应为对象")
        return
    urls = doc.get("relay_urls")
    if not isinstance(urls, list):
        errors.append("feedback.json relay_urls 应为数组")
        return
    if len(urls) > 5:
        errors.append(f"feedback.json relay_urls 最多 5 个，实际 {len(urls)} 个")
    for i, url in enumerate(urls):
        label = f"feedback.json relay_urls[{i}]"
        if not isinstance(url, str) or not url.startswith("https://") or len(url) > 300:
            errors.append(f"{label} 不是有效的 https 地址")
            continue
        try:
            u = urlsplit(url)
        except Exception:
            errors.append(f"{label} 无法解析")
            continue
        if not u.hostname or u.username is not None or u.password is not None or u.query or u.fragment:
            errors.append(f"{label} 不能包含账号、查询串或锚点")
    asset_state = "未知"
    try:
        with open(FEEDBACK_ASSET_FILE, "rb") as f:
            asset_raw = f.read()
        asset_state = "一致" if asset_raw == raw else "不一致"
        if asset_raw != raw:
            errors.append("client/app/src/main/assets/feedback.json 与根目录 feedback.json 不一致")
    except FileNotFoundError:
        asset_state = "缺失"
        errors.append("客户端 assets/feedback.json 不存在")

    if os.path.exists(FEEDBACK_SIG_FILE):
        try:
            with open(FEEDBACK_SIG_FILE, "rb") as f:
                sig_raw = f.read()
            sig = base64.b64decode(sig_raw.decode("utf-8").strip(), validate=True)
            if len(sig) != 64:
                errors.append("feedback.sig 长度应为 64 字节")
            else:
                from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey
                platform = load_platform("github")
                pub = base64.b64decode((platform.get("data_signing") or {}).get("public_key") or "", validate=True)
                Ed25519PublicKey.from_public_bytes(pub).verify(sig, raw)
            try:
                with open(FEEDBACK_ASSET_SIG_FILE, "rb") as f:
                    asset_sig_raw = f.read()
                if asset_sig_raw != sig_raw:
                    errors.append("client/app/src/main/assets/feedback.sig 与根目录 feedback.sig 不一致")
            except FileNotFoundError:
                errors.append("客户端 assets/feedback.sig 不存在（执行 scripts/sync_client_assets.py 同步）")
        except ImportError:
            warnings.append("未安装 cryptography，跳过 feedback.sig 验签")
        except Exception as e:
            errors.append(f"feedback.sig 校验失败: {e}")
    else:
        warnings.append("feedback.sig 尚未生成（CI 巡检签名后会提交）；客户端缺签名时回退内置配置")
        if os.path.exists(FEEDBACK_ASSET_SIG_FILE):
            errors.append("客户端 assets/feedback.sig 存在但根目录 feedback.sig 缺失")
    print(f"  relay_urls: {len(urls)} 个，assets 副本: {asset_state}")


def main():
    errors = []
    warnings = []

    # 1. 校验 nodes.json
    print("校验 nodes.json...")
    try:
        config = load_json_strict(NODES_FILE)
    except Exception as e:
        errors.append(f"nodes.json 解析失败: {e}")
        config = None

    if config:
        all_ids = set()
        if "categories" not in config:
            errors.append("nodes.json 缺少 categories 字段")
        else:
            for cat_name, cat_data in config["categories"].items():
                if cat_name not in VALID_CATEGORIES:
                    warnings.append(f"未知分类: {cat_name}")
                if "nodes" not in cat_data:
                    errors.append(f"分类 {cat_name} 缺少 nodes 字段")
                    continue
                for node in cat_data["nodes"]:
                    # 检查必填字段
                    for field in REQUIRED_NODE_FIELDS:
                        if field not in node:
                            errors.append(f"节点 {node.get('id', '?')} 缺少字段: {field}")
                    # 检查 ID 重复
                    nid = node.get("id")
                    if nid:
                        if nid in all_ids:
                            errors.append(f"重复的节点 ID: {nid}")
                        all_ids.add(nid)
                    # 检查 url_template 占位符：巡检按类别只提供部分字段，多一个就整轮崩
                    tpl = node.get("url_template") or ""
                    if tpl:
                        ph = set(re.findall(r"\{(\w+)\}", tpl))
                        unknown = ph - ALLOWED_TEMPLATE_FIELDS
                        if unknown:
                            errors.append(
                                f"节点 {nid} 的 url_template 含未知占位符 {sorted(unknown)}，"
                                "只支持 node_url/github_url/owner/repo/ref/path")
                        allowed = TEMPLATE_FIELDS_BY_CATEGORY.get(cat_name)
                        if allowed:
                            extra = ph - allowed
                            if extra:
                                errors.append(
                                    f"节点 {nid} 的 url_template 含该类别用不到的占位符 {sorted(extra)}，"
                                    f"巡检拼接时会 KeyError（{cat_name} 只支持 {sorted(allowed)}）")
                        if cat_name == "universal_proxy":
                            if "github_url" in ph and "path" in ph:
                                errors.append(f"节点 {nid} 的 url_template 同时含 github_url 和 path，巡检只走一种分支")
                            elif not ({"github_url", "path"} & ph):
                                errors.append(f"节点 {nid} 的 url_template 拼不出任意 URL（缺 github_url 或 path）")

                    # 检查 URL 格式
                    url = node.get("url", "")
                    if url and not url.startswith(("http://", "https://")) and "." not in url:
                        warnings.append(f"节点 {nid} 的 URL 格式可疑: {url}")
                    # 检查 supports
                    supports = node.get("supports", [])
                    if not supports:
                        warnings.append(f"节点 {nid} 的 supports 为空")

        total = sum(len(c.get("nodes", [])) for c in config["categories"].values())
        expected_total = config.get("total_nodes", 0)
        if total != expected_total:
            errors.append(f"total_nodes 字段({expected_total})与实际节点数({total})不一致")
        print(f"  节点总数: {total}，ID 无重复: {len(all_ids) == total}")

    # 2. 校验 sources.json
    print("校验 sources.json...")
    try:
        sources = load_json_strict(SOURCES_FILE)
        if "sources" not in sources:
            errors.append("sources.json 缺少 sources 字段")
        else:
            for s in sources["sources"]:
                if "id" not in s or "file_url" not in s:
                    errors.append(f"来源 {s.get('id', '?')} 缺少 id 或 file_url")
        print(f"  来源数: {len(sources.get('sources', []))}")
    except Exception as e:
        errors.append(f"sources.json 解析失败: {e}")

    # 3. 校验 pending.json
    print("校验 pending.json...")
    try:
        pending = load_json_strict(PENDING_FILE)
        pending_ids = set()
        for node in pending.get("nodes", []):
            nid = node.get("id")
            if nid in pending_ids:
                errors.append(f"pending 中重复的节点 ID: {nid}")
            pending_ids.add(nid)
        print(f"  待验证节点数: {len(pending.get('nodes', []))}")
    except Exception as e:
        errors.append(f"pending.json 解析失败: {e}")

    # 3b. 校验 active-nodes.json：对外接口只允许校验通过的节点
    print("校验 active-nodes.json...")
    node_urls = {}
    contract_cats = set()
    if config:
        for name, c in config["categories"].items():
            if is_contract_form(c.get("default_url_template")):
                contract_cats.add(name)
            for n in c.get("nodes", []):
                node_urls[n["id"]] = n["url"]
    try:
        active = load_json_strict(ACTIVE_FILE)
        statuses = load_json_strict(STATUS_FILE).get("nodes", {})
        active_nodes = active.get("nodes", [])
        if active.get("schema_version") != SCHEMA_VERSION:
            errors.append(f"active-nodes schema_version({active.get('schema_version')}) 与平台契约({SCHEMA_VERSION})不一致")
        for n in active_nodes:
            nid = n.get("id", "?")
            if not n.get("verified"):
                errors.append(f"active-nodes 含未通过内容校验的节点: {nid}")
            if nid not in node_urls:
                errors.append(f"active-nodes 节点 {nid} 不在 nodes.json 中")
            elif n.get("category") not in contract_cats:
                # 这类 URL 形态跟 contract 模板不同（jsDelivr 的 /gh/...），下游照模板拼会 404
                errors.append(f"active-nodes 混入非契约形态类目: {nid}({n.get('category')})")
            elif statuses.get(nid, {}).get("status") != "online":
                warnings.append(f"active-nodes 节点 {nid} 当前状态不是 online")
            if n.get("range_ok") is False:
                errors.append(f"active-nodes 含分段校验失败节点: {nid}")
            validate_node_health(n, statuses.get(nid, {}), "active-nodes", errors)
        if active.get("total_online") != len(active_nodes):
            errors.append(f"active-nodes total_online({active.get('total_online')}) 与实际条目({len(active_nodes)})不一致")

        # 榜单分散性：前排必须覆盖不同注册域，不能同一个域名家族连占两条
        apexes = [apex(n.get("domain", "")) for n in active_nodes]
        distinct = len(set(apexes))
        if active.get("distinct_domains") != distinct:
            errors.append(f"active-nodes distinct_domains({active.get('distinct_domains')}) 与实际注册域数({distinct})不一致")
        head = apexes[:min(len(apexes), distinct)]
        if len(set(head)) != len(head):
            dup = [a for a in set(head) if head.count(a) > 1]
            errors.append(f"active-nodes 前排注册域重复（分散策略未生效）: {dup}")
        for n in active_nodes:
            if n.get("apex") and n["apex"] != apex(n.get("domain", "")):
                errors.append(f"active-nodes 节点 {n.get('id','?')} 的 apex 字段与域名不符")
        print(f"  对外节点数: {len(active_nodes)}，注册域 {distinct} 个，全部已校验: {all(n.get('verified') for n in active_nodes)}")
    except FileNotFoundError:
        warnings.append("active-nodes.json 不存在，跳过校验")
    except Exception as e:
        errors.append(f"active-nodes.json 解析失败: {e}")

    # 3c2. 校验 bootstrap.json：冷启动文件必须能拼任意 URL，且不超出声明的条数
    print("校验 bootstrap.json...")
    try:
        boot = load_json_strict(BOOTSTRAP_FILE)
        b_nodes = boot.get("nodes", [])
        if boot.get("schema_version") != SCHEMA_VERSION:
            errors.append(f"bootstrap schema_version({boot.get('schema_version')}) 与平台契约({SCHEMA_VERSION})不一致")
        if boot.get("count") != len(b_nodes):
            errors.append(f"bootstrap count({boot.get('count')}) 与实际条目({len(b_nodes)})不一致")
        if not boot.get("fetch_path"):
            errors.append("bootstrap 缺少 fetch_path")
        if boot.get("attribution_required") is not True:
            errors.append("bootstrap 缺少 attribution_required=true")
        try:
            m_cat = {x.get("id"): x.get("category") for x in load_json_strict(MIRRORS_FILE).get("nodes", [])}
        except Exception:
            m_cat = {}
        b_ids = set()
        for n in b_nodes:
            nid = n.get("id", "?")
            if nid in b_ids:
                errors.append(f"bootstrap 重复节点: {nid}")
            b_ids.add(nid)
            tpl = n.get("url_template") or ""
            if "{github_url}" not in tpl:
                errors.append(f"bootstrap 节点 {nid} 的模板拼不出任意 URL: {tpl}")
            if m_cat.get(nid) and m_cat[nid] != "universal_proxy":
                errors.append(f"bootstrap 混入非通用代理节点: {nid}")
        print(f"  冷启动节点数: {len(b_nodes)}")
    except FileNotFoundError:
        warnings.append("bootstrap.json 不存在，跳过校验")
    except Exception as e:
        errors.append(f"bootstrap.json 解析失败: {e}")

    # 3c. 校验 mirrors.json：能力矩阵必须与状态一致，且不能混入未校验节点
    print("校验 mirrors.json...")
    try:
        mirrors = load_json_strict(MIRRORS_FILE)
        statuses = load_json_strict(STATUS_FILE).get("nodes", {})
        m_nodes = mirrors.get("nodes", [])
        if mirrors.get("schema_version") != SCHEMA_VERSION:
            errors.append(f"mirrors schema_version({mirrors.get('schema_version')}) 与平台契约({SCHEMA_VERSION})不一致")
        # 使用条款要求下游显示来源声明，两个对外文件都得带上这三项
        if mirrors.get("attribution_required") is not True:
            errors.append("mirrors 缺少 attribution_required=true")
        if not mirrors.get("attribution_text"):
            errors.append("mirrors 缺少 attribution_text")
        if mirrors.get("count") != len(m_nodes):
            errors.append(f"mirrors count({mirrors.get('count')}) 与实际条目({len(m_nodes)})不一致")
        ids = set()
        for n in m_nodes:
            nid = n.get("id", "?")
            if nid in ids:
                errors.append(f"mirrors 重复节点: {nid}")
            ids.add(nid)
            if not n.get("capabilities"):
                warnings.append(f"mirrors 节点 {nid} 没有任何能力标签")
            for cap in n.get("capabilities", []):
                if cap not in mirrors.get("contract", {}):
                    errors.append(f"mirrors 节点 {nid} 出现未知能力: {cap}")
            if nid in node_urls and statuses.get(nid, {}).get("status") != "online":
                warnings.append(f"mirrors 节点 {nid} 当前状态不是 online")
            if "apex" in n and n["apex"] != apex(n.get("domain", "")):
                errors.append(f"mirrors 节点 {nid} 的 apex 字段与域名不符")
            validate_node_health(n, statuses.get(nid, {}), "mirrors", errors)
        print(f"  能力矩阵节点数: {len(m_nodes)}，能力分布: {mirrors.get('by_capability')}")
    except FileNotFoundError:
        warnings.append("mirrors.json 不存在，跳过校验")
    except Exception as e:
        errors.append(f"mirrors.json 解析失败: {e}")

    # 3d. 校验 status.json 状态语义：verified 只在 online 时成立
    print("校验 status.json...")
    try:
        status_doc = load_json_strict(STATUS_FILE)
        statuses = status_doc.get("nodes", {})
        summary = status_doc.get("summary") or {}
        # summary 是对外展示的数字来源，跟节点实际状态漂了就是 README 和页面一起错
        expected = {
            "total": len(statuses),
            "online": sum(1 for e in statuses.values() if e.get("status") == "online"),
            "verified": sum(1 for e in statuses.values() if e.get("status") == "online" and e.get("verified")),
            "unstable": sum(1 for e in statuses.values() if e.get("status") == "unstable"),
            "offline": sum(1 for e in statuses.values() if e.get("status") == "offline"),
            "dead": sum(1 for e in statuses.values() if e.get("status") == "dead"),
            "unverified": sum(1 for e in statuses.values() if e.get("status") == "unverified"),
        }
        if not summary:
            warnings.append("status.json 缺少 summary，跳过一致性校验")
        else:
            for key, val in expected.items():
                if summary.get(key) != val:
                    errors.append(f"status.summary.{key}({summary.get(key)}) 与节点实际({val})不一致")
            if "unverified_online" in summary:
                uo = sum(1 for e in statuses.values() if e.get("status") == "online" and not e.get("verified"))
                if summary["unverified_online"] != uo:
                    errors.append(f"status.summary.unverified_online({summary['unverified_online']}) 与实际({uo})不一致")
        stale = [nid for nid, e in statuses.items() if e.get("verified") and e.get("status") != "online"]
        if stale:
            errors.append(f"status 里 verified=true 但状态不是 online: {stale[:5]}（共 {len(stale)} 个）")
        no_ts = sum(1 for e in statuses.values() if e.get("verified") and not e.get("verified_at"))
        if no_ts:
            warnings.append(f"status 里 {no_ts} 条 verified 缺 verified_at（旧数据，下一轮巡检补齐）")
        for nid, e in statuses.items():
            validate_range_fields(e, nid, errors)
            if "checks_total" not in e and "checks_passed" not in e:
                continue
            total = e.get("checks_total")
            passed = e.get("checks_passed")
            if isinstance(total, bool) or not isinstance(total, int) or total < 0:
                errors.append(f"status 节点 {nid} 的 checks_total 非法: {total!r}")
                continue
            if isinstance(passed, bool) or not isinstance(passed, int) or passed < 0 or passed > total:
                errors.append(f"status 节点 {nid} 的 checks_passed({passed!r}) 超出 checks_total({total})")
            reasons = e.get("failure_reasons")
            if reasons is not None and not isinstance(reasons, dict):
                errors.append(f"status 节点 {nid} 的 failure_reasons 应为对象")
            elif isinstance(reasons, dict):
                for reason, count in reasons.items():
                    if isinstance(count, bool) or not isinstance(count, int) or count < 0:
                        errors.append(f"status 节点 {nid} 的 failure_reasons.{reason} 非法: {count!r}")
        print(f"  状态记录: {len(statuses)} 条，语义矛盾: {len(stale)} 条")
    except FileNotFoundError:
        warnings.append("status.json 不存在，跳过校验")
    except Exception as e:
        errors.append(f"status.json 解析失败: {e}")

    # 3e. 校验 graveyard：同一域名反复退役不应产生重复记录
    print("校验 graveyard.json...")
    try:
        g_nodes = load_json_strict(GRAVEYARD_FILE).get("nodes", [])
        g_ids = [n.get("id") for n in g_nodes]
        g_dups = sorted({i for i in g_ids if g_ids.count(i) > 1})
        if g_dups:
            errors.append(f"graveyard 存在重复 id: {g_dups[:5]}（共 {len(g_dups)} 个）")
        print(f"  已退役记录: {len(g_nodes)} 条，重复: {len(g_dups)} 条")
    except FileNotFoundError:
        warnings.append("graveyard.json 不存在，跳过校验")
    except Exception as e:
        errors.append(f"graveyard.json 解析失败: {e}")

    # 3f. 校验文档里的 URL 模板与 contract.py 一致（模板改动容易漏文档）
    print("校验 docs/integration.md 模板...")
    try:
        doc_text = open(INTEGRATION_DOC, "r", encoding="utf-8").read()
        missing = [cap for cap, tpl in URL_CONTRACT.items() if tpl not in doc_text]
        if missing:
            errors.append(f"docs/integration.md 缺少/过期的模板: {missing}（以 scripts/contract.py 为准）")
        print(f"  文档模板: {len(URL_CONTRACT) - len(missing)}/{len(URL_CONTRACT)} 一致")
    except FileNotFoundError:
        warnings.append("docs/integration.md 不存在，跳过模板一致性校验")
    except Exception as e:
        errors.append(f"docs/integration.md 读取失败: {e}")

    # 3g. 校验反馈中继配置与签名
    validate_feedback(errors, warnings)

    # 4. 校验平台分层与 v1 兼容副本；测试注入临时文件路径时跳过仓库级检查
    if os.path.realpath(ACTIVE_FILE) == os.path.realpath(data_path("active-nodes.json")):
        validate_layout(errors, warnings)

    # 输出结果
    print(f"\n{'='*40}")
    if errors:
        print(f"❌ 发现 {len(errors)} 个错误:")
        for e in errors:
            print(f"  - {e}")
    else:
        print("✅ 无错误")

    if warnings:
        print(f"⚠️  {len(warnings)} 个警告:")
        for w in warnings:
            print(f"  - {w}")

    if errors:
        sys.exit(1)


if __name__ == "__main__":
    main()
