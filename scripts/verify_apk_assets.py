#!/usr/bin/env python3
"""校验 APK 内置数据资产与仓库源文件逐字节一致。

用于 release 构建收尾：防止同步了根目录快照/反馈配置但忘记更新 assets，
导致安装包内仍是旧快照或旧反馈中继地址。
"""
import argparse
import hashlib
import os
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

REQUIRED = (
    ("assets/mirrors.json", ("mirrors.json", "client/app/src/main/assets/mirrors.json")),
    ("assets/mirrors.sig", ("mirrors.sig", "client/app/src/main/assets/mirrors.sig")),
    ("assets/bootstrap.json", ("bootstrap.json", "client/app/src/main/assets/bootstrap.json")),
    ("assets/feedback.json", ("feedback.json", "client/app/src/main/assets/feedback.json")),
)
OPTIONAL = (
    ("assets/feedback.sig", ("feedback.sig", "client/app/src/main/assets/feedback.sig")),
)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def check_group(zf, names, entry, sources, required):
    if entry not in names:
        if required:
            return f"APK 缺少 {entry}"
        return None
    apk_data = zf.read(entry)
    checked = 0
    for source in sources:
        path = os.path.join(ROOT, source)
        if not os.path.exists(path):
            if required:
                return f"仓库缺少 {source}"
            continue
        with open(path, "rb") as f:
            repo_data = f.read()
        if repo_data != apk_data:
            return f"{entry} 与 {source} 不一致（apk {sha256(apk_data)[:12]}，repo {sha256(repo_data)[:12]}）"
        checked += 1
    if required and checked == 0:
        return f"{entry} 没有可核对的仓库源文件"
    if checked:
        print(f"  OK {entry} ({len(apk_data)} 字节, sha256 {sha256(apk_data)[:12]})")
    return None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True)
    args = parser.parse_args()
    apk = os.path.abspath(args.apk)
    if not os.path.isfile(apk):
        sys.exit(f"APK 不存在: {apk}")
    errors = []
    with zipfile.ZipFile(apk) as zf:
        names = set(zf.namelist())
        for entry, sources in REQUIRED:
            err = check_group(zf, names, entry, sources, required=True)
            if err:
                errors.append(err)
        for entry, sources in OPTIONAL:
            err = check_group(zf, names, entry, sources, required=False)
            if err:
                errors.append(err)
    if errors:
        print("APK 内置资产校验失败:")
        for err in errors:
            print(f"  - {err}")
        sys.exit(1)
    print("APK 内置资产校验通过")


if __name__ == "__main__":
    main()