# BACKLOG（MirrorHub）

> 审查口径：只列问题不动方案；完成项划掉并标 commit。

## 本轮完成（2026-12-04，缺口盘点后的三项补漏）
- [x] P0 巡检断流无告警：schedule 被平台延迟/丢弃时没有 run 失败，原 failure 告警不响。
      加 `scripts/check_freshness.py`（读 status.json 的 checked_at，超 8 小时推送飞书并退出 2）、
      独立 `freshness.yml`（cron 与巡检错开半小时，run 标红便于发现），6 条离线用例
- [x] P1 页面看不出数据陈旧：加 8 小时阈值提示条，页面自己判断，不依赖 CI 是否跑到
- [x] P1 README 与契约脱节：补 `url_template` / `capabilities` / `attribution_*` / `schema_version`
      字段说明与拼法硬规则，去掉写死的「每 6 小时刷新一次」
- [x] P2 shell 示例滞后：改读 mirrors.json（原读 nodes.json，数据里根本没有 url_template），
      按 capabilities 过滤、模板自带协议时只填域名、curl 失败不写缓存

## 本轮完成（2026-12-04，清理策略按 workflow 分组）
- [x] `cleanup_workflow_runs.py` 原 `KEEP_RUNS=20` 跨 workflow 合计，Tests/Pages 一多就把
      Health Check 挤到只剩 6 条（实测）。改为按 workflow 分组各留 `--keep-per-workflow`（默认 10）：
      当前 run 与 queued/in_progress 一律不删，只删 completed；加 `--dry-run`、`--max-pages`、连续失败熔断
- [x] 7 条离线用例：单流保留、跨流不再互相挤占、本次 run 在尾部、未完成不删、不足上限、
      workflow 改名仍同组、空列表
- [x] 对真实仓库 dry-run：27 条记录，Health Check 6 / Tests 7 / Pages 10，计划删除 4 条 Pages 旧记录

## 待办（下轮）
- [ ] P2 `import_from_mirrorcn.py` 不在任何 workflow 里，确认是手动工具还是死脚本，别留悬空入口
- [ ] P2 `sync_nodes` / 三个生成器 / `notify_feishu` / `cleanup_workflow_runs` 仍无测试
- [ ] P2 仓库 topics、homepage 为空；页面无 description/OG
- [ ] 数据减负与分仓（等契约 v2 再动）
- [ ] tag / Release 发布锚点（等确认）


## 已修（2026-11-30，分支 fix/verify-content）
- [x] P0-1 测速只判 HTTP 200、不校验内容 → 改为内容校验（43cc038）
- [x] P0-2 active-nodes 被假节点污染 → 只输出 verified 节点、按真实延迟排序（43cc038）
- [x] P1-2 latency None 时 sum() 崩溃 → history 只在有数值时追加（43cc038）
- [x] P1-4 README「连续失败 1-2 次」与代码矛盾 → 文案改实际口径（43cc038）
- [x] P2-2 sync 429 重试整段重复 → 抽公共函数（52bcc85）
- [x] P2-4 avg_latency 用截断前 history → 改用截断后序列（43cc038）
- [x] P2-5 cdn_raw 带宽测速格式错 → 支持 url_template（43cc038）
- [x] P2-6 内容证伪的节点要等 28 轮 → 连续 2 轮即退役（43cc038）
- [x] 自动发现噪声（pages.dev/AI 站）→ 只保留代理特征域名（52bcc85）
- [x] validate 不校验对外清单 → 新增 active-nodes 校验（52bcc85）
- [x] 运行记录只留本次 → 保留最近 20 条（52bcc85）
- [x] release 测试地址 octocat v1.0.0 已 404 → 换 cli/cli 校验文件（43cc038）

## 定性修正
- [已废] 原 P1-3「workflow 强推/amend 压历史」：那是 10-09 本地旧快照的判断，**
  远端 main 早已是合并 + 不强推**，该条不成立；仅运行记录清理策略有问题（已修）。

## 待办
- [x] P0-3 泛域名提取失控：pending 曾到 4384 条且只进不出。已加 14 天 TTL 归档 + graveyard 30 天禁回填，
  队列收敛，本轮归档 4045 条待验证超期记录（pending 剩 ~339）
- [x] P1-1 generate_active_nodes 在线节点不足时越界 → 复核 `active[:3]`/`spread_by_apex` 空列表均安全，无残留
- [x] P2-1 test_nodes 的 unstable 打印分支（死代码）→ grep 无 `unstable` 残留
- [x] P2-7 五文件非原子写入 → 统一走 `jsonio.save_json`（临时文件 + os.replace）
- [ ] P3 generate_node_id 点/连字符归一可能碰撞
- [x] 存量数据清理：内容校验上线并跑满多轮后，现状 252 正式节点 / 87 verified / 891 已退役（数据截至本轮巡检）

## 未核实
- generate_readme 已读，README 数字均为动态生成，无硬编码
- 本地分支与远端 main 已对齐（fix/verify-content 基于 460a919）
- 沙箱网络与 GitHub Actions runner 出口不同，延迟排序需以 CI 结果为准

## 综合缺口盘点（2026-11-30，合并后补充）
- [x] 库存无上限：pending 侧已加 TTL + 禁回填收敛；正式节点侧退役由 DEAD_THRESHOLD 控制，暂不再需要总量上限
- [ ] 测速样本老化风险：release 样本 cli/cli v2.0.0 是 2021 年老资产，部分镜像不缓存冷门小文件，长期留意换样本或双样本冗余
- [ ] CI 全量耗时观察：1046 节点内容校验+带宽测速一轮 runtime 未实测（估 10-20 分钟），看首轮 run 是否逼近超时，必要时分片
- [ ] 下游契约：active-nodes.json 新增字段向后兼容，但 EmuHub-CN（Accelerator.kt 消费端）解析容错未同步验证；BUILTIN_NODES 兜底名单建议复核（gh.con.sh 待核）
- [ ] 发现渠道单一化：import_from_mirrorcn 只收带延迟数据的条目，同步源质量下降时库存会萎缩
- [x] 接入文档缺失：README 已带 URL 模板示例，另有 docs/integration.md、docs/node-format.md
- [x] 路线 A 网页端（链接生成器 + 状态看板）：index.html 单文件，读 mirrors.json，随仓库 Pages 发布

## 第二批完成（2026-11-30，多领域接入适配）
- [x] 内容校验改精确比对（raw 逐字 + 长度上界；release 校验 checksums 行格式），堵住"落地页夹带 Hello World!"的假阳性（d12d062）
- [x] 已校验节点补测 clone / api，写入 status.json 的 capabilities（d12d062）
- [x] 新增 mirrors.json 能力矩阵 + contract 模板，CI 加生成步骤，validate 覆盖计数与未知能力（d5b3f37）
- [x] 接入文档按能力矩阵重写：README 生成器、docs/integration.md、docs/node-format.md、examples/python（45741a1）

## 本轮新记的疑点
- [x] active-nodes 前排延迟 60-130ms 是否落地页伪装：已由精确内容校验定性，前排节点均通过真实文件比对；沙箱出口 502 属本地网络限制，不构成判定依据。

- [已废] 原「按 `X-VE-Vortex-IP` 判同运营方」：该头是本机/CI 出口代理加的，不是对端标的。
  证据：`curl -I https://example.com`、`https://www.baidu.com` 返回同一个 `X-VE-Vortex-IP: 59.110.66.117`；
  同一批域名在 CI 里全部显示 `101.201.255.224`，正好是那一轮 runner 的出口 IP。之前"`.xyz` 簇和
  gh-proxy.org 家族共用 101.201.255.224"的结论由这条噪声推出来的，作废。顺带试过的两个替代特征
  也不能用：404 页面正文全是 GitHub 上游的 `404: Not Found`，各节点字节相同；raw 的 ETag 各镜像相同，
  按它去重会把不同运营方合并。

- [x] P1 榜单分散化（改法落在可证伪的层面上）：不猜运营方，改按**注册域**分散——
  同注册域下的子域（`cdn./v6./edgeone.` 这类）共用一套后端，属于同一个可失效单元。
  `scripts/domain_utils.py` 提供 apex 提取与 `spread_by_apex`，`generate_active_nodes.py`
  改为"按延迟排序后第一轮每个注册域各取一条，全部取过才回填"，`index.html` 候选列表同一规则取前 8，
  `validate.py` 校验前排注册域不重复 + `distinct_domains` 与实际一致。现状：86 个校验通过节点、
  68 个注册域，前 20 条覆盖 20 个不同注册域。

- [ ] P2 未证实的同源：`.xyz` 簇里多个独立注册域（`820828.xyz` / `zzrbk.xyz` / `996986.xyz` …）
  命名与延迟高度相似，怀疑同一运营方，但目前没有可靠指纹能证明（响应头不可信、404 正文与 ETag 无区分度）。
  注册域分散对这类"多域名同源"无效。可选方向：在 CI runner 上采 TLS 证书签发/握手特征、
  或多域名交叉请求同一冷门路径做响应时间相关性分析；成本高、结论弱，暂不做。

## 本轮完成（2026-12-02，状态语义 + 队列收敛）
- [x] status.json 的 verified 语义修复：失败分支置 false，成功时写 verified_at。
  原来 `verified` 只在成功时赋值，节点挂了仍是 true，实测 5 条 `unstable + verified:true` 被下游误读
- [x] pending 增加 14 天 TTL：超期未通过内容校验即归档进 graveyard，并在 pending 淘汰后同步更新时间戳
- [x] graveyard 按 id 去重：历史数据里有 6 个域名重复退役记录，加载时保留最新一条，写入口改 upsert
- [x] sync 不再回填近期退役域名：`recently_dead_domains()` 按 DEAD_BLOCK_DAYS=30 过滤，
  pending 淘汰多少就不会被下一轮同步原样加回来
- [x] validate 增加两项语义校验：`verified=true` 必须对应 `online`、graveyard 不得有重复 id

## 本轮完成（2026-12-02，代码层收敛）
- [x] 契约单点化：`scripts/contract.py` 持有 `URL_CONTRACT` 与 `SCHEMA_VERSION`，
  `generate_active_nodes.py`、`generate_mirrors.py` 从这里取；`validate.py` 新增
  「docs/integration.md 模板必须与 contract.py 一致」校验，改模板漏文档会直接报错
- [x] JSON 读写收敛：`scripts/jsonio.py` 提供 `load_json` / `load_json_strict` / `save_json`，
  原子写（同目录临时文件 + fsync + os.replace），替掉 8 处重复实现
- [x] `active-nodes.json` 补 `schema_version`，与 `mirrors.json` 同源（都在 contract.py）
- [x] 清死代码：未用 import、`update_status` 里没用的 `prev`、`test_nodes` 里没用的 `text`、无占位符 f-string

## 本轮完成（2026-12-03，测试与流水线加固）
- [x] 补 22 条离线单元测试（`tests/`），覆盖 apex 归一、spread_by_apex、jsonio 原子写、
  `_verify` 四类内容判定、verified 清理、pending TTL、graveyard 去重、validate 语义校验
- [x] 新增 `ci-test.yml`：push main / PR 时跑 pytest，10 分钟超时，纯离线
- [x] `health-check.yml` 加 `timeout-minutes: 30`、concurrency 锁（不取消在跑的那轮）、
  `if: failure()` 失败告警步骤；`notify_feishu.py` 增加 `--failure` 模式

## 本轮完成（2026-12-03，节点自检 CLI）
- [x] `tools/check-node.py`：单文件、无依赖，按契约拼 raw/release 样本 URL 做真实内容比对，
  输出 HTTP 状态/耗时/失败原因，`--from mirrors.json --id` 可直接查榜单节点
- [x] 实锤：`gh.con.sh`（EmuHub-CN 兜底名单里那个）返回 200，正文是
  `Suspent due to abuse report. @ 2024 gh.con.sh`，服务早已停用——只看状态码会当成可用节点，
  下游兜底名单需要换掉
- [x] 4 条用例覆盖 CLI：正常节点、200 但正文不对、HTML 落地页、连不上

## 本轮完成（2026-12-03，URL 形态契约）
- [x] `contract.py` 加 `is_contract_form` / `node_template`：只有「域名 + 原始 URL」形态的类目能用
  contract 默认模板
- [x] `active-nodes.json` 剔除 cdn_raw（jsDelivr 等），`validate.py` 加了对应拦截
- [x] `mirrors.json` 每节点输出 `url_template` + `url_template_policy`，文档写明占位符差异
  与「模板自带 https:// 时 {node_url} 只填域名」
- [x] `tools/check-node.py`、`index.html` 按节点模板拼；页面实测 raw 链接得到
  `https://cdn.jsdelivr.net/gh/octocat/Hello-World@master/README`，该地址 200 且内容正确

## 本轮完成（2026-12-04，示例对齐 + 产物浏览）
- [x] `mirrors.json` 补 `attribution_required/text/url`，`validate.py` 拦截缺失
- [x] `examples/python`：按节点 `url_template` 拼，模板自带 `https://` 时只填域名；4 条用例
- [x] `examples/kotlin`：改拉 `mirrors.json`，按 `capabilities` 过滤，删掉 cdn_raw 死分支；
      用 kotlinc 1.9.24 + serialization 插件实际编译通过
- [x] 页面加「项目产物」：输入 `owner/repo`，经 api 节点拉最近 5 个 Release 与附件，
      每个附件给复制加速链接 / 原始链接；节点 404 不中断、失败换下一个、最后直连兜底
- [x] 实测：`cli/cli` 拉到 5 个 Release，生成
      `https://cdn.gh-proxy.org/https://github.com/cli/cli/releases/download/v2.106.1/gh_2.106.1_checksums.txt`，
      下载 200、字节数 1971 与 API 报告一致

## 观察点
- 下一轮巡检核对：pending 归档数量、CI 单轮耗时是否随队列收敛而下降（此前 4636 节点约 9.7 分钟）
