#!/usr/bin/env python3
"""对外节点清单的白名单与黑名单过滤。

domain_allowlist.json：只有注册域（apex）在名单内的节点才能进对外 JSON。
domain_blocklist.json：维护者明确要求不再收录的域名（opt-out），同步和生成时都跳过。
源数据 nodes.json / pending.json / graveyard.json 保留全量，方便以后调整名单后重新生成。
"""
import os

from jsonio import load_json
from domain_utils import apex, host_of as url_host

HERE = os.path.dirname(os.path.abspath(__file__))
ALLOWLIST_FILE = os.path.join(HERE, "domain_allowlist.json")
BLOCKLIST_FILE = os.path.join(HERE, "domain_blocklist.json")


def load_allowed_apex(path=ALLOWLIST_FILE):
    data = load_json(path, {"allowed_apex": []})
    return {str(x).strip().lower() for x in (data.get("allowed_apex") or []) if str(x).strip()}


def load_blocked_domains(path=BLOCKLIST_FILE):
    data = load_json(path, {"domains": []})
    return {str(x).strip().lower().rstrip(".") for x in (data.get("domains") or []) if str(x).strip()}


def host_of(node):
    domain = (node.get("domain") or "").strip().lower()
    if domain:
        return url_host(domain)
    return url_host(node.get("url") or "")


def is_allowed_node(node, allowed_apex):
    host = host_of(node)
    return bool(host) and apex(host) in allowed_apex


def is_blocked_host(host, blocked_domains):
    host = (host or "").strip().lower().rstrip(".")
    if not host or not blocked_domains:
        return False
    return any(host == b or host.endswith("." + b) for b in blocked_domains)


def is_blocked_node(node, blocked_domains):
    return is_blocked_host(host_of(node), blocked_domains)


def filter_blocked_domains(domains, blocked_domains):
    return {d for d in domains if not is_blocked_host(d, blocked_domains)}


def filter_allowlisted(nodes, allowed_apex):
    """返回 (保留节点, 被过滤节点 id 列表)。"""
    kept, skipped = [], []
    for n in nodes:
        if is_allowed_node(n, allowed_apex):
            kept.append(n)
        else:
            skipped.append(n.get("id") or host_of(n) or "?")
    return kept, skipped


def filter_excluded(nodes, allowed_apex, blocked_domains):
    """黑名单优先于白名单：返回 (保留节点, 被过滤节点 id 列表)。"""
    kept, skipped = [], []
    for n in nodes:
        if is_blocked_node(n, blocked_domains) or not is_allowed_node(n, allowed_apex):
            skipped.append(n.get("id") or host_of(n) or "?")
        else:
            kept.append(n)
    return kept, skipped