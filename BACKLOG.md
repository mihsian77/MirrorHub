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
