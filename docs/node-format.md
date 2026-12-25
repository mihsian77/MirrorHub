# 节点格式说明

> 正式数据目录为 `data/github/`；根目录同名文件是 v1 兼容副本，供旧客户端和 Pages 读取。仓库分层约定见 [repo-layout.md](repo-layout.md)。

## nodes.json 结构

```json
{
  "version": "1.0",
  "updated_at": "<本轮巡检时间>",
  "total_nodes": "<节点总数>",
  "categories": {
    "universal_proxy": {
      "description": "通用前缀式代理",
      "default_url_template": "{node_url}/{github_url}",
      "nodes": [...]
    }
  }
}
```

## 节点字段

| 字段 | 必填 | 说明 |
|------|------|------|
| `id` | ✅ | 唯一标识：先转义域名里的连字符，再把 `.`/`/` 替换为 `-`，避免 `a-b.com` 与 `a.b.com` 撞车 |
| `name` | ✅ | 显示名称 |
| `url` | ✅ | 节点域名或完整 URL |
| `supports` | ✅ | 支持的流量类型：`release`/`archive`/`blob`/`raw`/`clone`/`web` |
| `url_template` | ❌ | 自定义 URL 模板，覆盖分类默认模板 |
| `location` | ❌ | 服务器位置 |
| `provider` | ❌ | 运营方 |
| `notes` | ❌ | 备注 |

## url_template 变量

| 变量 | 说明 |
|------|------|
| `{node_url}` | 节点 URL |
| `{github_url}` | 完整的 GitHub URL |
| `{owner}` | 仓库所有者 |
| `{repo}` | 仓库名 |
| `{ref}` | 分支/tag/commit |
| `{path}` | 文件路径 |

## active-nodes.json 结构（一键接入）

只收录通过内容校验的在线节点，分段校验通过的优先、未测其次，同组按延迟排序，再按单轮输出上限与注册域分散截断；分段校验失败的节点不进入本文件。顶层为来源与策略元信息，`nodes` 为节点数组。

### 顶层字段

| 字段 | 说明 |
|------|------|
| `source` / `source_url` | 数据来源名称与仓库地址 |
| `license` | 数据协议 |
| `attribution_required` | 是否必须在 UI 显示来源声明 |
| `attribution_text` / `attribution_url` | 来源声明文案与链接 |
| `usage_policy` | 接入与二次分发条款 |
| `schema_version` | 结构版本号 |
| `contract` | 通用 URL 模板，按能力（`raw`/`release`/`clone`/`api`）区分 |
| `verified_policy` | 收录校验口径 |
| `selection_policy` | 节点挑选与注册域分散口径 |
| `updated_at` | 本轮巡检更新时间 |
| `freshness_hours` | 超过这么多小时没更新就算陈旧；页面和巡检告警用同一个值 |
| `total_verified` / `distinct_domains` / `total_online` | 校验通过总数 / 注册域数 / 在线节点数 |
| `nodes` | 节点数组，字段见下表 |

### 节点字段

| 字段 | 必填 | 说明 |
|------|------|------|
| `id` | ✅ | 唯一标识 |
| `name` | ✅ | 显示名称 |
| `domain` | ✅ | 节点域名 |
| `apex` | ✅ | 注册域（apex domain） |
| `category` | ✅ | 分类，取值见 `integration.md` 节点分类表 |
| `latency_ms` | ✅ | 最近测速延迟（毫秒） |
| `bandwidth_mbps` | ❌ | 实测带宽（Mbps），无数据为 `null` |
| `capabilities` | ✅ | 巡检实测能力：`raw`/`release`/`clone`/`api` |
| `verified` | ✅ | 是否通过内容校验 |

### 节点体检字段（active-nodes.json / mirrors.json）

`active-nodes.json` 与 `mirrors.json` 的节点都带以下体检字段；这是 `schema_version: 1` 的兼容追加，旧快照可能缺省，旧客户端可忽略。统计从启用该字段的巡检轮次开始累计，不回填历史轮次；一次检查内容校验通过指 `status == online` 且 `verified == true`。

| 字段 | 说明 |
|------|------|
| `last_verified_at` | 最近一次通过内容校验的时间（ISO8601 UTC）；从未通过或旧快照为 `null` |
| `verification_evidence` | 最近一次通过内容校验的证据摘要：`url`（校验样本）、`http_status`、`content_matched`、`checked_at`；无证据为 `null` |
| `success_rate` | 累计内容校验成功率（`checks_passed / checks_total`），保留四位小数；`checks_total` 为 0 时为 `null` |
| `checks_total` | 启用统计后的累计检查次数 |
| `failure_reasons` | 失败原因累计计数对象，常见键：`net_error`、`http_error`、`html_landing`、`content_mismatch`、`exception`、`no_result`、`content_unverified`；无失败为 `{}` |
| `range_ok` | 最近一次固定 512KB Range 校验是否通过：`true` 分段响应与总长一致；`false` 不支持或响应异常；`null`/缺省为未测。`false` 的节点不进入 `active-nodes.json`，单流下载仍可用 |
| `range_error` | `range_ok=false` 时的原因：`range_unsupported`（返回 200/405/416/501）、`bad_content_range`（206 但区间或总长不符）、`range_short`（实读不足）、`range_content_mismatch`（返回 HTML）、`range_http_*`、`range_timeout`、`range_net_error`、`build_failed` |
| `release_range_ok` | 通用代理对已知 Release 资产请求 `bytes=0-0` 的分段校验结果，取值同上；非 release 形态为 `null` |
| `release_range_error` | `release_range_ok=false` 时的原因，口径同 `range_error` |

> 该文件节点不带 `url` / `url_template`，用 `domain` 套 `contract` 模板拼接；按能力区分形态的节点见 `mirrors.json`。

## 清单签名

`active-nodes.json` 与 `mirrors.json` 都带 Ed25519 分离签名，签的是 JSON 文件原始字节：

- `active-nodes.json` -> `active-nodes.sig`
- `mirrors.json` -> `mirrors.sig`
- `.sig` 内容：64 字节签名 Base64 后加换行
- 公钥：`AZa3BeVVwumqkH5UztaF26bBNubH02t4SBAdMef3HYg=`（32 字节 Raw 公钥的 Base64，也登记在 `platforms/github/platform.json` 的 `data_signing`）
- 拒绝策略：验签失败或缺少签名不采用该清单；客户端保留旧快照或回退安装包内置快照

## status.json 节点状态字段

| 字段 | 说明 |
|------|------|
| `status` | `online`/`unstable`/`offline`/`dead`/`unverified`。`online` 只表示连得上，不等于内容校验通过——web 镜像这类没有可比对的样本，只能测可达性 |
| `latency_ms` | 最近一次测速延迟（毫秒） |
| `avg_latency_ms` | 最近10次平均延迟 |
| `consecutive_failures` | 连续失败次数 |
| `content_failures` | 内容校验连续失败次数（落地页/软 404 计数，到阈值走快速退役） |
| `capabilities` | 巡检实测支持的能力：`raw`/`release`/`clone`/`api` |
| `range_ok` / `range_error` / `release_range_ok` / `release_range_error` | 最近一次 Range 校验结论与错误原因；在线但校验失败时写入 `false`，节点掉线或未测时为 `null` |
| `verified_at` | 最近一次通过内容校验的时间；后续失败保留 |
| `checks_total` / `checks_passed` | 启用体检统计后的累计检查次数 / 内容校验通过次数 |
| `failure_reasons` | 失败原因累计计数对象 |
| `last_verified_url` / `last_verified_http_status` | 最近一次通过内容校验的样本 URL 与 HTTP 状态 |
| `last_check` | 最后检查时间 |
| `first_failed_at` | 首次失败时间 |
| `history` | 最近10次延迟记录 |

## status.json 的 summary 怎么读

`online` 是"能连上"的数量，包含 web 镜像这类无法做内容校验的节点；`verified` 是内容校验通过的数量。
两者之间的差值单独记在 `unverified_online`。

**接入方判断节点能不能用，看 `verified`，不要只看 `online`。**

## 状态流转

```
unverified ──测速成功且内容校验通过──→ online
online ──连续3次网络失败──→ unstable
unstable ──测速成功──→ online
任意状态 ──内容校验连续2轮不通过──→ dead（移入 graveyard.json）
unstable ──网络类连续失败多轮──→ dead（移入 graveyard.json）
```

`supports` 是节点自报的能力，`capabilities` 是巡检实测出来的，两者不一致时以 `capabilities` 为准。

## pending.json 待验证节点

新发现的节点先进入 pending.json，经过一次测速成功后自动加入 nodes.json。

额外字段：
- `category`：预期分类
- `added_at`：加入时间
- `source`：来源（`auto_sync`/`manual`/`code_search`）

## graveyard.json 已失效节点

彻底失效的节点移入 graveyard.json，保留历史记录。如果节点恢复，可以手动移回 pending.json 重新验证。

额外字段：
- `category`：原分类
- `removed_at`：移除时间
- `reason`：移除原因
- `first_failed_at`：首次失败时间
