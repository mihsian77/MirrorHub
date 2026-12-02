#!/usr/bin/env python3
"""JSON 读写公共实现

统一两件事：
- 读：缺文件时的默认值语义一致（原来每个脚本各写一份，迟早分叉）
- 写：先写临时文件再 os.replace，避免 CI 中途挂掉留下半截 JSON

注意写的是"整文件替换"，不是增量；同一轮里多个脚本写同一文件仍会互相覆盖，
这点靠调用顺序保证（test → update_status → generate_* → validate）。
"""
import json
import os
import tempfile


def load_json(path, default=None):
    """文件不存在或为空时返回 default（默认空 dict）"""
    if not os.path.exists(path):
        return default if default is not None else {}
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def load_json_strict(path):
    """文件必须存在，缺失直接抛 FileNotFoundError（校验脚本用）"""
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def save_json(path, data):
    """原子写：同目录临时文件 + fsync + os.replace"""
    directory = os.path.dirname(os.path.abspath(path)) or "."
    fd, tmp = tempfile.mkstemp(dir=directory, prefix=".tmp-", suffix=".json")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
            f.write("\n")
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, path)
    except BaseException:
        if os.path.exists(tmp):
            os.unlink(tmp)
        raise
