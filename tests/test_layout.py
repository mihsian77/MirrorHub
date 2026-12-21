"""仓库分层与 v1 兼容层：平台定义、数据目录、根目录副本保持一致。"""
import base64
import json
import os

import pytest

import layout


def test_platform_manifest_is_layered():
    p = layout.load_platform("github")
    assert p["id"] == "github"
    assert p["storage"]["data_dir"] == "data/github"
    assert "url_contract" in p
    assert p["search"]["supported"] is True


def test_contract_uses_platform_manifest():
    import contract
    p = layout.load_platform("github")
    assert contract.SCHEMA_VERSION == p["schema_version"]
    assert contract.URL_CONTRACT == p["url_contract"]


def test_v1_legacy_files_match_canonical():
    p = layout.load_platform("github")
    for name in p["storage"]["legacy_public_files"]:
        canonical = layout.data_path(name)
        legacy = layout.legacy_path(name)
        assert os.path.exists(canonical), canonical
        assert os.path.exists(legacy), legacy
        with open(canonical, "rb") as cf, open(legacy, "rb") as lf:
            assert cf.read() == lf.read(), name


def test_data_signing_manifest_and_files():
    p = layout.load_platform("github")
    signing = p["data_signing"]
    assert signing["algorithm"] == "ed25519"
    pub = base64.b64decode(signing["public_key"], validate=True)
    assert len(pub) == 32
    assert signing["signatures"] == {
        "active-nodes.json": "active-nodes.sig",
        "mirrors.json": "mirrors.sig",
    }
    for data_name, sig_name in signing["signatures"].items():
        sig_text = open(layout.data_path(sig_name), encoding="utf-8").read()
        sig = base64.b64decode(sig_text.strip(), validate=True)
        assert len(sig) == 64, sig_name
        assert sig_text.endswith("\n"), sig_name
        assert os.path.exists(layout.legacy_path(sig_name))


def test_client_public_key_matches_platform_manifest():
    p = layout.load_platform("github")
    key = p["data_signing"]["public_key"]
    path = os.path.join(
        layout.ROOT, "client", "core", "src", "io", "github", "mihsian77",
        "mirrorhub", "NodeSignature.kt",
    )
    assert key in open(path, encoding="utf-8").read()


def test_signatures_verify_with_installed_crypto():
    pytest.importorskip("cryptography")
    from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

    p = layout.load_platform("github")
    pub = Ed25519PublicKey.from_public_bytes(base64.b64decode(p["data_signing"]["public_key"]))
    for data_name, sig_name in p["data_signing"]["signatures"].items():
        sig = base64.b64decode(open(layout.data_path(sig_name), encoding="utf-8").read().strip())
        data = open(layout.data_path(data_name), "rb").read()
        pub.verify(sig, data)


def test_runtime_file_is_ignored_in_gitignore():
    root = layout.ROOT
    with open(os.path.join(root, ".gitignore"), encoding="utf-8") as f:
        ignored = {line.strip() for line in f if line.strip()}
    assert "/data/*/test-results.json" in ignored