"""接入示例的自检：示例必须和契约一致，否则下游照抄就踩坑"""
import importlib.util
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _python_example():
    spec = importlib.util.spec_from_file_location(
        "mirrorhub_example", os.path.join(ROOT, "examples", "python", "mirrorhub.py"))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def _mirrors(nodes):
    return {"contract": _python_example().DEFAULT_CONTRACT, "nodes": nodes}


def test_universal_proxy_prefix_form():
    m = _python_example()
    m._cache = _mirrors([{"url": "https://gh-proxy.com", "capabilities": ["release"],
                          "url_template": "{node_url}/{github_url}"}])
    url = m.build_url(m._cache["nodes"][0], "release", owner="cli", repo="cli",
                      tag="v2.0.0", file="x.txt")
    assert url == "https://gh-proxy.com/https://github.com/cli/cli/releases/download/v2.0.0/x.txt"


def test_cdn_raw_uses_own_template():
    m = _python_example()
    node = {"url": "cdn.jsdelivr.net", "capabilities": ["raw"],
            "url_template": "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}"}
    m._cache = _mirrors([node])
    # 模板自带 https://，所以 {node_url} 只填域名（节点 url 本身没有 scheme）
    assert m.build_url(node, "raw", owner="octocat", repo="Hello-World",
                       ref="master", path="README") == \
        "https://cdn.jsdelivr.net/gh/octocat/Hello-World@master/README"


def test_cdn_raw_has_no_release_form():
    m = _python_example()
    node = {"url": "cdn.jsdelivr.net", "capabilities": ["raw"],
            "url_template": "https://{node_url}/gh/{owner}/{repo}@{ref}/{path}"}
    m._cache = _mirrors([node])
    assert m.build_url(node, "release", owner="a", repo="b", tag="v1", file="f") is None


def test_fallback_to_contract_without_template():
    m = _python_example()
    node = {"url": "https://gh.example.com", "capabilities": ["release"]}
    m._cache = _mirrors([node])
    assert m.build_url(node, "release", owner="o", repo="r", tag="t", file="f") == \
        "https://gh.example.com/https://github.com/o/r/releases/download/t/f"
