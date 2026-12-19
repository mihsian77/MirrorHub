"""仓库分层与 v1 兼容层：平台定义、数据目录、根目录副本保持一致。"""
import json
import os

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


def test_runtime_file_is_ignored_in_gitignore():
    root = layout.ROOT
    with open(os.path.join(root, ".gitignore"), encoding="utf-8") as f:
        ignored = {line.strip() for line in f if line.strip()}
    assert "/data/*/test-results.json" in ignored