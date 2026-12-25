#!/usr/bin/env python3
"""域名小工具：取注册域（apex）

只做粗粒度归一，不引入公共后缀库：
- 取 host，去掉端口和大小写差异
- 常见两级公共后缀（com.cn / co.uk 之类）取三级，其余取两级

用途是榜单分散：同一个注册域下的多个子域视为同一个可失效单元，
榜单里优先各取一条，避免某个运营方把前几名占满。
"""

TWO_LEVEL_SUFFIXES = {
    "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
    "co.uk", "org.uk", "ac.uk",
    "com.hk", "com.tw", "com.sg", "com.au", "com.br", "com.ru",
    "co.jp", "co.kr", "co.nz", "co.za",
    "eu.org",
}


def host_of(url):
    """从 url 或裸域名里取出 host（小写、无端口）"""
    s = (url or "").strip()
    if "//" in s:
        s = s.split("//", 1)[1]
    s = s.split("/", 1)[0]
    if "@" in s:
        s = s.rsplit("@", 1)[1]
    if s.startswith("["):  # IPv6 字面量
        s = s.split("]", 1)[0] + "]"
    elif ":" in s:
        s = s.split(":", 1)[0]
    return s.lower().rstrip(".")


def apex(url):
    """注册域：cdn.gh-proxy.org -> gh-proxy.org"""
    host = host_of(url)
    if not host:
        return ""
    labels = host.split(".")
    if len(labels) >= 3 and ".".join(labels[-2:]) in TWO_LEVEL_SUFFIXES:
        return ".".join(labels[-3:])
    if len(labels) >= 2:
        return ".".join(labels[-2:])
    return host


def spread_by_apex(items, limit, key=lambda x: x):
    """按注册域分散取前 limit 条

    items 需已按优先级排好。第一轮每个注册域只取一条，全部取过之后才回填第二、第三条，
    这样榜单前排的条目不会扎堆在同一个可失效单元上。
    """
    groups = {}
    order = []
    for it in items:
        a = apex(key(it))
        if a not in groups:
            groups[a] = []
            order.append(a)
        groups[a].append(it)

    out = []
    depth = 0
    while len(out) < limit:
        progressed = False
        for a in order:
            if depth < len(groups[a]):
                out.append(groups[a][depth])
                progressed = True
                if len(out) >= limit:
                    break
        if not progressed:
            break
        depth += 1
    return out
