#!/usr/bin/env python3
"""对 active-nodes.json 生成 Ed25519 分离签名（active-nodes.sig）。

- 私钥来源：环境变量 DATA_SIGNING_KEY（PKCS8 PEM）。仅存在于 CI secret，不出仓库。
- 签名对象：active-nodes.json 的原始字节。客户端（EmuBox 等）内置对应公钥验签，
  验签失败整份清单作废——防止清单被篡改后把下载流量引向恶意代理（投毒通道）。
- 签名前按 domain_allowlist.json 终检一遍域名：签名即盖章，白名单外的域名拒绝签发（fail-closed）。
"""
import base64
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from domain_utils import apex
from jsonio import load_json
from layout import data_path, write_published_text
from allowlist import load_blocked_domains, is_blocked_node

HERE = os.path.dirname(os.path.abspath(__file__))
NODES_FILE = data_path("active-nodes.json")
SIG_FILE = data_path("active-nodes.sig")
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

    data = open(NODES_FILE, "rb").read()

    # 白名单终检：签名即盖章，域名不合规直接拒绝签发
    import json
    doc = json.loads(data)
    allowed = set(load_json(ALLOWLIST_FILE, {"allowed_apex": []}).get("allowed_apex") or [])
    blocked = load_blocked_domains()
    bad = []
    for n in doc.get("nodes", []):
        host = (n.get("domain") or "").strip().lower()
        if is_blocked_node(n, blocked):
            bad.append((n.get("id") or host) + "(opt-out)")
        elif not host or apex(host) not in allowed:
            bad.append(n.get("id") or host)
    if bad:
        sys.exit(f"拒绝签名：{len(bad)} 个节点域名不在白名单内或命中黑名单: {bad}")

    sig = key.sign(data)
    write_published_text(
        SIG_FILE,
        base64.b64encode(sig).decode() + "\n",
        "active-nodes.sig",
    )
    print(f"✅ active-nodes.sig 已生成（内容 {len(data)} 字节，签名 {len(sig)} 字节，节点 {len(doc.get('nodes', []))} 个）")


if __name__ == "__main__":
    main()
