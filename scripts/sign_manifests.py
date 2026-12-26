#!/usr/bin/env python3
"""对 active-nodes.json、mirrors.json 与 feedback.json 生成 Ed25519 分离签名。

- 私钥来源：环境变量 DATA_SIGNING_KEY（PKCS8 PEM）。仅存在于 CI secret，不出仓库。
- 签名对象：对应 JSON 的原始字节；mirrors.json 是客户端实际消费的节点清单，
  active-nodes.json 给外部接入方使用，feedback.json 是客户端读取的免登录反馈中继配置，
  三份都签。
- 客户端内置对应公钥验签，验签失败整份清单/配置作废，防止下载流量或被引向恶意代理、
  反馈中继地址被篡改。
- 节点清单签名前按 domain_allowlist.json 终检一遍域名：签名即盖章，白名单外的域名拒绝签发（fail-closed）。
"""
import base64
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from domain_utils import apex
from jsonio import load_json
from layout import data_path, legacy_path, write_published_text
from allowlist import load_blocked_domains, is_blocked_node

HERE = os.path.dirname(os.path.abspath(__file__))
# (JSON, 签名, 是否位于 data/github；feedback.json 目前只在仓库根目录)
TARGETS = (
    ("active-nodes.json", "active-nodes.sig", True),
    ("mirrors.json", "mirrors.sig", True),
    ("feedback.json", "feedback.sig", False),
)
ALLOWLIST_FILE = os.path.join(HERE, "domain_allowlist.json")


def main():
    pem = os.environ.get("DATA_SIGNING_KEY", "")
    if not pem.strip():
        sys.exit("缺少 DATA_SIGNING_KEY 环境变量（Ed25519 私钥 PEM）——不签名就不发布")
    try:
        key = serialization.load_pem_private_key(pem.encode(), password=None)
    except Exception as e:
        sys.exit(f"DATA_SIGNING_KEY 解析失败: {e}")
    if not isinstance(key, Ed25519PrivateKey):
        sys.exit("DATA_SIGNING_KEY 不是 Ed25519 私钥")

    allowed = set(load_json(ALLOWLIST_FILE, {"allowed_apex": []}).get("allowed_apex") or [])
    blocked = load_blocked_domains()

    for json_name, sig_name, in_data in TARGETS:
        data_file = data_path(json_name) if in_data else legacy_path(json_name)
        sig_file = data_path(sig_name) if in_data else legacy_path(sig_name)
        if not os.path.isfile(data_file):
            sys.exit(f"缺少 {json_name}，拒绝签名")
        with open(data_file, "rb") as f:
            data = f.read()
        try:
            doc = json.loads(data)
        except Exception as e:
            sys.exit(f"{json_name} 解析失败: {e}")

        if json_name == "feedback.json":
            from urllib.parse import urlsplit
            urls = doc.get("relay_urls") if isinstance(doc, dict) else None
            bad_url = not isinstance(urls, list) or len(urls) > 5
            if not bad_url:
                for u in urls:
                    if not isinstance(u, str) or not u.startswith("https://") or len(u) > 300:
                        bad_url = True
                        break
                    parsed = urlsplit(u)
                    if not parsed.hostname or parsed.username is not None or parsed.password is not None or parsed.query or parsed.fragment:
                        bad_url = True
                        break
            if bad_url:
                sys.exit("拒绝签名 feedback.json：relay_urls 必须是最多 5 个不带账号、查询串或锚点的 https 地址")
        else:
            # 白名单终检：签名即盖章，域名不合规直接拒绝签发
            bad = []
            for n in doc.get("nodes", []):
                host = (n.get("domain") or "").strip().lower()
                if is_blocked_node(n, blocked):
                    bad.append((n.get("id") or host) + "(opt-out)")
                elif not host or apex(host) not in allowed:
                    bad.append(n.get("id") or host)
            if bad:
                sys.exit(f"拒绝签名 {json_name}：{len(bad)} 个节点域名不在白名单内或命中黑名单: {bad}")

        sig = key.sign(data)
        write_published_text(
            sig_file,
            base64.b64encode(sig).decode() + "\n",
            sig_name if in_data else None,
        )
        detail = f"节点 {len(doc.get('nodes', []))} 个" if json_name != "feedback.json" else f"中继 {len(doc.get('relay_urls', []))} 个"
        print(f"✅ {sig_name} 已生成（内容 {len(data)} 字节，签名 {len(sig)} 字节，{detail}）")


if __name__ == "__main__":
    main()
