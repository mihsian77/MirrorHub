#!/bin/bash
# MirrorHub Shell 接入示例
# 用法：source mirrorhub.sh，然后调用 get_fastest_url "<github_url>" [capability]
#
# 数据源是 mirrors.json：每个节点自带 capabilities 和 url_template，
# 不要拿 nodes.json 的裸地址套通用模板 —— CDN 类节点那样拼必然 404。

MIRRORHUB_MIRRORS_URL="${MIRRORHUB_MIRRORS_URL:-https://raw.githubusercontent.com/mihsian77/MirrorHub/main/mirrors.json}"
MIRRORHUB_CACHE_DIR="${MIRRORHUB_CACHE_DIR:-/tmp/mirrorhub}"
MIRRORHUB_CACHE_TTL="${MIRRORHUB_CACHE_TTL:-3600}"

mkdir -p "$MIRRORHUB_CACHE_DIR"

# 拉取配置（带缓存）。curl 失败不写缓存，免得把错误页缓存一小时
_mirrorhub_fetch() {
    local url="$1" cache_file="$2"
    local now mtime=0
    now=$(date +%s)
    if [ -f "$cache_file" ]; then
        mtime=$(stat -c %Y "$cache_file" 2>/dev/null || stat -f %m "$cache_file" 2>/dev/null || echo 0)
    fi
    if [ $((now - mtime)) -lt "$MIRRORHUB_CACHE_TTL" ]; then
        cat "$cache_file"
        return 0
    fi
    if curl -fsS --max-time 10 "$url" -o "$cache_file.tmp" 2>/dev/null; then
        mv "$cache_file.tmp" "$cache_file"
        cat "$cache_file"
    else
        rm -f "$cache_file.tmp"
        echo "[mirrorhub] 拉取失败: $url" >&2
        [ -f "$cache_file" ] && cat "$cache_file"   # 用过期缓存兜底
        return 1
    fi
}

# 取最快的可用下载地址
# 用法: url=$(get_fastest_url "https://github.com/owner/repo/releases/download/v1.0/file.zip" release)
# 第二个参数是能力类型，默认 release；raw 场景传 raw
get_fastest_url() {
    local github_url="$1" cap="${2:-release}"
    if [ -z "$github_url" ]; then
        echo "[mirrorhub] 缺少 github_url" >&2
        return 2
    fi
    local mirrors_file="$MIRRORHUB_CACHE_DIR/mirrors.json"
    if ! _mirrorhub_fetch "$MIRRORHUB_MIRRORS_URL" "$mirrors_file" > /dev/null && [ ! -s "$mirrors_file" ]; then
        # 既没拉到也没有旧缓存：直接返回，别把 python 的 traceback 丢给调用方
        echo "[mirrorhub] 拿不到 mirrors.json，且没有可用缓存" >&2
        return 3
    fi

    if ! command -v python3 > /dev/null 2>&1; then
        # 没有 python3 时只能赌一个通用代理，且要求地址本身是完整 URL
        echo "https://gh-proxy.com/$github_url"
        return 0
    fi

    python3 - "$mirrors_file" "$github_url" "$cap" <<'PY'
import json, sys

path, gh, cap = sys.argv[1], sys.argv[2], sys.argv[3]
with open(path, encoding='utf-8') as f:
    data = json.load(f)

def build(node):
    tpl = node.get('url_template') or '{node_url}/{github_url}'
    # 模板里没有 {github_url} 的节点拼不出任意下载地址（jsDelivr 那类只能按仓库形状拼）
    if '{github_url}' not in tpl:
        return None
    base = (node.get('url') or '').strip().rstrip('/')
    if not base.startswith('http'):
        base = 'https://' + base
    # 模板自带协议时 {node_url} 只填域名，否则填完整 url
    head = tpl.lstrip()
    if head.startswith(('https://{node_url', 'http://{node_url')):
        node_url = base.split('://', 1)[1]
    else:
        node_url = base
    out = tpl.replace('{node_url}', node_url).replace('{github_url}', gh)
    # 没替换干净的模板说明还有别的占位符（{owner}/{path} 等），本函数不支持
    if '{' in out:
        return None
    return out

cands = [n for n in data.get('nodes', []) if cap in (n.get('capabilities') or [])]
cands.sort(key=lambda n: n.get('latency_ms') or 99999)
for n in cands[:5]:
    u = build(n)
    if u:
        print(u)
        break
else:
    print('[mirrorhub] mirrors.json 里没有能拼 %s 的节点' % cap, file=sys.stderr)
    sys.exit(3)
PY
}

# 列出在线节点（按延迟），默认列前 20
list_online_nodes() {
    local limit="${1:-20}"
    local mirrors_file="$MIRRORHUB_CACHE_DIR/mirrors.json"
    if ! _mirrorhub_fetch "$MIRRORHUB_MIRRORS_URL" "$mirrors_file" > /dev/null && [ ! -s "$mirrors_file" ]; then
        echo "[mirrorhub] 拿不到 mirrors.json，且没有可用缓存" >&2
        return 3
    fi
    python3 - "$mirrors_file" "$limit" <<'PY'
import json, sys
path, limit = sys.argv[1], int(sys.argv[2])
with open(path, encoding='utf-8') as f:
    data = json.load(f)
nodes = sorted(data.get('nodes', []), key=lambda n: n.get('latency_ms') or 99999)
for n in nodes[:limit]:
    caps = ','.join(n.get('capabilities') or [])
    print('%-6s %-28s %-22s %s' % (str(n.get('latency_ms') or '-') + 'ms',
                                    (n.get('name') or n.get('id'))[:26],
                                    (n.get('domain') or '')[:20],
                                    caps))
PY
}

# 使用示例：
# source mirrorhub.sh
# url=$(get_fastest_url "https://github.com/owner/repo/releases/download/v1.0/file.zip")
# curl -L -o file.zip "$url"
# url=$(get_fastest_url "https://raw.githubusercontent.com/owner/repo/main/README.md" raw)
# list_online_nodes 10
