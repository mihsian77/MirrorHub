import json

import pytest

from jsonio import load_json, load_json_strict, save_json


def test_load_json_default_when_missing(tmp_path):
    assert load_json(str(tmp_path / "none.json"), {"a": 1}) == {"a": 1}
    assert load_json(str(tmp_path / "none.json")) == {}


def test_load_json_strict_raises(tmp_path):
    with pytest.raises(FileNotFoundError):
        load_json_strict(str(tmp_path / "none.json"))


def test_save_json_atomic_no_tmp_left(tmp_path):
    target = tmp_path / "out.json"
    save_json(str(target), {"k": "中文"})
    assert json.loads(target.read_text(encoding="utf-8")) == {"k": "中文"}
    assert [p.name for p in tmp_path.iterdir()] == ["out.json"]


def test_save_json_overwrites(tmp_path):
    target = tmp_path / "out.json"
    save_json(str(target), {"v": 1})
    save_json(str(target), {"v": 2})
    assert json.loads(target.read_text(encoding="utf-8"))["v"] == 2
