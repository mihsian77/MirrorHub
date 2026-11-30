# BACKLOG（MirrorHub）

> 审查口径：只列问题不动方案；完成项划掉并标 commit。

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
- [ ] P0-3 泛域名提取失控（nodes 1046 / pending 4375）：已加特征过滤，存量仍需一轮清理
- [ ] P1-1 generate_active_nodes 在线节点 <3 时越界 → 已修打印，但 MAX_NODES 截断逻辑保留
- [ ] P2-1 test_nodes 的 unstable 打印分支（死代码）→ 已随内容校验重写，确认无残留
- [ ] P2-7 五文件非原子写入
- [ ] P3 generate_node_id 点/连字符归一可能碰撞
- [ ] 存量数据清理：69 条可用 vs 977 条不可用，等 CI 跑 2 轮后的实际清理效果

## 未核实
- generate_readme 已读，README 数字均为动态生成，无硬编码
- 本地分支与远端 main 已对齐（fix/verify-content 基于 460a919）
- 沙箱网络与 GitHub Actions runner 出口不同，延迟排序需以 CI 结果为准

## 综合缺口盘点（2026-11-30，合并后补充）
- [ ] 库存无上限：发现域名直接入库，nodes/pending 持续膨胀（当前存量见上），建议入库前预检或设总量上限
- [ ] 测速样本老化风险：release 样本 cli/cli v2.0.0 是 2021 年老资产，部分镜像不缓存冷门小文件，长期留意换样本或双样本冗余
- [ ] CI 全量耗时观察：1046 节点内容校验+带宽测速一轮 runtime 未实测（估 10-20 分钟），看首轮 run 是否逼近超时，必要时分片
- [ ] 下游契约：active-nodes.json 新增字段向后兼容，但 EmuHub-CN（Accelerator.kt 消费端）解析容错未同步验证；BUILTIN_NODES 兜底名单建议复核（gh.con.sh 待核）
- [ ] 发现渠道单一化：import_from_mirrorcn 只收带延迟数据的条目，同步源质量下降时库存会萎缩
- [ ] 接入文档缺失：URL 模板格式（节点/{url}）没写进 README，消费端只能翻代码猜
- [x] 路线 A 网页端（链接生成器 + 状态看板）：index.html 单文件，读 mirrors.json，随仓库 Pages 发布

## 第二批完成（2026-11-30，多领域接入适配）
- [x] 内容校验改精确比对（raw 逐字 + 长度上界；release 校验 checksums 行格式），堵住"落地页夹带 Hello World!"的假阳性（d12d062）
- [x] 已校验节点补测 clone / api，写入 status.json 的 capabilities（d12d062）
- [x] 新增 mirrors.json 能力矩阵 + contract 模板，CI 加生成步骤，validate 覆盖计数与未知能力（d5b3f37）
- [x] 接入文档按能力矩阵重写：README 生成器、docs/integration.md、docs/node-format.md、examples/python（45741a1）

## 本轮新记的疑点
- active-nodes 榜单前 20 条延迟 60-130ms，被怀疑是落地页伪装；实测对照发现 CI runner 在境外，真代理回源也在百毫秒级，沙箱出口 502 属本地网络限制，不构成"节点已死"的证据。精确校验上线后由下一轮巡检定性。

- [ ] P1 榜单同源化：最快的一批节点响应头里 `X-VE-Vortex-IP: 101.201.255.224` 相同，
  说明是同一运营方的多个域名（`.xyz` 簇 + gh-proxy.org 家族）。按域名去重挡不住，
  接入方拿到的"前 8 个候选"实际是一条命。下一步按指纹去重（响应头标记或上游 IP），
  每个运营方只留最快的一条进 active-nodes / mirrors。

## 观察点
- 即时巡检已触发（存量清理第 1 轮），12 小时内两轮后 active-nodes 应只剩内容校验通过节点；届时核对实际清理效果
