#!/usr/bin/env python3
"""把仓库根目录的客户端配置与签名同步到 APK assets。

巡检会更新根目录的 mirrors/bootstrap 快照，签名步骤会更新反馈配置签名；
安装包只读取 client/app/src/main/assets，漏同步时 release 构建末尾的资产校验会失败。
"""
import os
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSET_DIR = os.path.join(ROOT, "client", "app", "src", "main", "assets")

REQUIRED_FILES = (
    "mirrors.json",
    "mirrors.sig",
    "bootstrap.json",
    "feedback.json",
)
OPTIONAL_FILES = ("feedback.sig",)


def sync(root=ROOT, asset_dir=ASSET_DIR):
    """复制必选文件，按需复制签名；可选源文件不存在时移除旧副本。"""
    os.makedirs(asset_dir, exist_ok=True)
    copied = []
    for name in REQUIRED_FILES:
        src = os.path.join(root, name)
        if not os.path.isfile(src):
            raise FileNotFoundError(f"缺少源文件: {src}")
        dst = os.path.join(asset_dir, name)
        shutil.copyfile(src, dst)
        copied.append(name)
    for name in OPTIONAL_FILES:
        src = os.path.join(root, name)
        dst = os.path.join(asset_dir, name)
        if os.path.isfile(src):
            shutil.copyfile(src, dst)
            copied.append(name)
        elif os.path.exists(dst):
            os.remove(dst)
    return copied


def main():
    try:
        copied = sync()
    except OSError as e:
        sys.exit(f"同步客户端内置资产失败: {e}")
    print("已同步客户端内置资产: " + ", ".join(copied))


if __name__ == "__main__":
    main()