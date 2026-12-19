#!/usr/bin/env python3
"""对外数据契约的唯一来源。

URL 模板和 schema 版本只在这里定义：
- generate_active_nodes.py / generate_mirrors.py 从这里取值写入 JSON
- validate.py 用它校对 docs/integration.md，防止文档里的模板和代码漂移

v1 兼容层保留这里的导出名不变，值从 platforms/github/platform.json 读取。
"""

from layout import load_platform

_PLATFORM = load_platform("github")
SCHEMA_VERSION = _PLATFORM["schema_version"]

URL_CONTRACT = dict(_PLATFORM["url_contract"])

# nodes.json 里通用前缀代理的默认模板；只有这一类才吃上面 URL_CONTRACT 的拼法
DEFAULT_PROXY_TEMPLATE = _PLATFORM["default_proxy_template"]


def is_contract_form(default_template):
    """类目默认模板是否就是「节点域名 + 原始 GitHub URL」的通用前缀形态。

    cdn_raw（jsDelivr 那类）用的是 /gh/{owner}/{repo}@{ref}/{path}，套通用模板必然 404，
    不能混进 active-nodes.json 这种「拉下来直接按 contract 拼」的列表里。
    """
    return (default_template or "").strip() == DEFAULT_PROXY_TEMPLATE


def node_template(cat_cfg, node):
    """节点实际使用的 URL 模板：节点自带的优先，否则用类目默认。"""
    return node.get("url_template") or cat_cfg.get("default_url_template")