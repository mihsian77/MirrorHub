#!/usr/bin/env python3
"""对外数据契约的唯一来源

URL 模板和 schema 版本只在这里定义：
- generate_active_nodes.py / generate_mirrors.py 从这里取值写入 JSON
- validate.py 用它校对 docs/integration.md，防止文档里的模板和代码漂移
"""

SCHEMA_VERSION = "1"

# 模板本身不带 scheme，{node} 是含 scheme 的完整 url
URL_CONTRACT = {
    "raw": "{node}/https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}",
    "release": "{node}/https://github.com/{owner}/{repo}/releases/download/{tag}/{file}",
    "clone": "git clone {node}/https://github.com/{owner}/{repo}.git",
    "api": "{node}/https://api.github.com/{path}",
}
