"""测速样本配置：版本号从 checksums 样本地址推导。"""
import test_nodes


def test_release_expect_follows_sample_url_version():
    expected = test_nodes.release_expect(
        "https://github.com/cli/cli/releases/download/v2.108.0/gh_2.108.0_checksums.txt"
    )
    assert expected["kind"] == "checksums"
    assert expected["require"] == ["gh_2.108.0_linux_amd64.tar.gz"]
    assert expected["min_hash_lines"] == 2


def test_release_expect_falls_back_when_url_unknown():
    expected = test_nodes.release_expect("https://example.com/sample.txt")
    assert expected["require"] == ["gh_2.108.0_linux_amd64.tar.gz"]