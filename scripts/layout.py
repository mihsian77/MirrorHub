#!/usr/bin/env python3
"""仓库分层路径与 v1 兼容写入。

v1 阶段约定：
- platforms/<id>/platform.json 是平台元数据；
- data/<id>/ 是该平台的正式数据目录；
- 根目录同名文件是旧版对外路径的兼容副本，由生成/状态脚本同步写入。
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PLATFORMS_DIR = os.path.join(ROOT, "platforms")
DATA_DIR = os.path.join(ROOT, "data")
DEFAULT_PLATFORM = "github"


def load_platform(platform_id=DEFAULT_PLATFORM):
    path = os.path.join(PLATFORMS_DIR, platform_id, "platform.json")
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def data_path(filename, platform_id=DEFAULT_PLATFORM):
    return os.path.join(DATA_DIR, platform_id, filename)


def legacy_path(filename):
    return os.path.join(ROOT, filename)


def _is_canonical_github(path):
    """只有真正写到 data/github 时才同步根目录，测试里的临时路径不能被写回仓库。"""
    return os.path.realpath(os.path.dirname(os.path.abspath(path))) == os.path.realpath(
        data_path("")
    )


def save_published_json(path, data, legacy_name=None):
    """写正式 JSON 文件；若写的是 GitHub 正式目录，再同步根目录兼容副本。"""
    from jsonio import save_json

    save_json(path, data)
    if legacy_name and _is_canonical_github(path):
        save_json(legacy_path(legacy_name), data)


def write_published_text(path, text, legacy_name=None):
    """写文本发布文件（如签名）；需要时同步根目录兼容副本。"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    if legacy_name and _is_canonical_github(path):
        with open(legacy_path(legacy_name), "w", encoding="utf-8") as f:
            f.write(text)