#!/usr/bin/env python3
"""MirrorHub Python 接入示例
用法：复制本文件到项目中，调用 get_fastest_url()

数据源是 mirrors.json：只有通过内容校验的节点，且带 capabilities（能力为巡检实测，不是节点自报）
"""
import json
import time
import urllib.request
from typing import Optional

MIRRORS_URL = "https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json"
CACHE_TTL = 1800  # 半小时

_cache = None
_last_fetch = 0

DEFAULT_CONTRACT = {
    "raw": "{node}/https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}",
    "release": "{node}/https://github.com/{owner}/{repo}/releases/download/{tag}/{file}",
    "clone": "git clone {node}/https://github.com/{owner}/{repo}.git",
    "api": "{node}/https://api.github.com/{path}",
}


def _refresh():
    """拉取镜像清单，失败时沿用旧缓存"""
    global _cache, _last_fetch
    if _cache is not None and time.time() - _last_fetch < CACHE_TTL:
        return
    try:
        req = urllib.request.Request(MIRRORS_URL, headers={"User-Agent": "MirrorHub-Client/1.0"})
        with urllib.request.urlopen(req, timeout=10) as resp:
            _cache = json.loads(resp.read().decode("utf-8"))
            _last_fetch = time.time()
    except Exception:
        pass


def get_candidates(capability: str = "release", limit: int = 3) -> list:
    """按能力取候选节点，已按延迟排序"""
    _refresh()
    if not _cache:
        return []
    nodes = [n for n in _cache.get("nodes", []) if capability in n.get("capabilities", [])]
    nodes.sort(key=lambda n: n.get("latency_ms") or 99999)
    return nodes[:limit]


def _abs_url(node: dict) -> str:
    """节点地址补全 scheme（mirrors 里的 cdn_raw 只存域名）"""
    url = node.get("url") or ""
    return url if url.startswith("http") else "https://" + url


def _template_for(node: dict, capability: str) -> Optional[str]:
    """节点自带的 url_template 优先，但它不一定支持当前形态"""
    tpl = node.get("url_template")
    if not tpl:
        return ((_cache or {}).get("contract") or DEFAULT_CONTRACT).get(capability)
    if "{github_url}" in tpl:
        return tpl
    if capability == "raw" and "{path}" in tpl:
        return tpl
    return None


def _github_url(capability: str, **kwargs) -> str:
    """原始 GitHub 地址，给模板里的 {github_url} 用"""
    owner, repo = kwargs.get("owner", ""), kwargs.get("repo", "")
    if capability == "raw":
        return f"https://raw.githubusercontent.com/{owner}/{repo}/{kwargs.get('ref','')}/{kwargs.get('path','')}"
    if capability == "release":
        return f"https://github.com/{owner}/{repo}/releases/download/{kwargs.get('tag','')}/{kwargs.get('file','')}"
    if capability == "clone":
        return f"https://github.com/{owner}/{repo}.git"
    if capability == "api":
        return f"https://api.github.com/{kwargs.get('path','')}"
    return ""


def build_url(node: dict, capability: str, **kwargs) -> Optional[str]:
    """按节点模板拼加速地址；节点没带模板才用 contract 的默认模板"""
    template = _template_for(node, capability)
    if not template:
        return None

    base = _abs_url(node)
    # 模板自己写了协议（https://{node_url}/...）时只填域名，否则填完整 url
    head = template.lstrip()
    node_url = base.split("://", 1)[1].rstrip("/") if head.startswith(("https://{node_url", "http://{node_url")) else base

    if capability == "clone":
        # clone 的模板是整条 git 命令，拼出可直接执行的一行
        return template.format(node=base, node_url=node_url, github_url=_github_url(capability, **kwargs),
                               owner=kwargs.get("owner", ""), repo=kwargs.get("repo", ""))
    fill = {"node": base, "node_url": node_url, "github_url": _github_url(capability, **kwargs)}
    fill.update({k: v for k, v in kwargs.items() if k != "node"})
    try:
        return template.format(**fill)
    except KeyError:
        return None


def get_fastest_url(owner: str, repo: str, capability: str = "release", **kwargs) -> Optional[str]:
    """拿最快的可用加速地址，没有则返回 None（调用方走直连）

    release -> 需要 tag / file
    raw     -> 需要 ref / path
    api     -> 需要 path
    clone   -> 返回可执行的 git clone 命令
    """
    for node in get_candidates(capability):
        url = build_url(node, capability, owner=owner, repo=repo, **kwargs)
        if url:
            return url
    return None


def get_attribution() -> Optional[dict]:
    """来源声明，按条款要在 UI 里显示"""
    _refresh()
    if not _cache:
        return None
    return {
        "text": "节点由 MirrorHub 提供",
        "url": _cache.get("source_url", "https://github.com/mihsian77/MirrorHub"),
        "license": _cache.get("license", "MIT"),
    }


if __name__ == "__main__":
    url = get_fastest_url("cli", "cli", "release", tag="v2.0.0", file="gh_2.0.0_checksums.txt")
    print(f"release 加速: {url}" if url else "无可用的 release 节点，走直连")

    url = get_fastest_url("octocat", "Hello-World", "raw", ref="master", path="README")
    print(f"raw 加速:     {url}" if url else "无可用的 raw 节点，走直连")

    print("\n候选节点（release）：")
    for n in get_candidates("release", limit=10):
        print(f"  {n['latency_ms']:>6}ms  {n['domain']:<24} {n['capabilities']}")
