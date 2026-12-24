import os

import pytest

import sync_client_assets


def test_sync_copies_required_and_optional_files(tmp_path):
    root = tmp_path / "repo"
    assets = root / "client/app/src/main/assets"
    root.mkdir()
    for name in ("mirrors.json", "mirrors.sig", "bootstrap.json", "feedback.json", "feedback.sig"):
        (root / name).write_text(name, encoding="utf-8")
    copied = sync_client_assets.sync(str(root), str(assets))
    assert copied == ["mirrors.json", "mirrors.sig", "bootstrap.json", "feedback.json", "feedback.sig"]
    for name in copied:
        assert (assets / name).read_text(encoding="utf-8") == name


def test_sync_removes_stale_optional_sig(tmp_path):
    root = tmp_path / "repo"
    assets = root / "client/app/src/main/assets"
    root.mkdir()
    assets.mkdir(parents=True)
    for name in ("mirrors.json", "mirrors.sig", "bootstrap.json", "feedback.json"):
        (root / name).write_text(name, encoding="utf-8")
    (assets / "feedback.sig").write_text("stale", encoding="utf-8")
    sync_client_assets.sync(str(root), str(assets))
    assert not (assets / "feedback.sig").exists()


def test_sync_rejects_missing_required_file(tmp_path):
    root = tmp_path / "repo"
    root.mkdir()
    with pytest.raises(FileNotFoundError, match="mirrors.json"):
        sync_client_assets.sync(str(root), str(root / "assets"))