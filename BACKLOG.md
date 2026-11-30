# BACKLOG（MirrorHub）

## 疑点回写（2026-11-30 综合审查）
> 只列问题不动方案，等级：P0 数据可用性 / P1 崩溃与一致性 / P2 冗余。

- [ ] P0-1 test_nodes.py 测速只判 HTTP 200、不校验响应内容，soft-404 全过（实测 microsoftedge 返回 HTML 落地页仍判 online）
- [ ] P0-2 active-nodes.json Top20 被假节点污染（20 个中仅 v6.gh-proxy.org 疑似真实），消费者（EmuHub-CN）拉取后下载全链失败
- [ ] P0-3 extract_domains_generic 泛提取失控 + 黑名单只精确匹配，nodes.json 膨胀至 1046 条、pending 积压 4375 条
- [ ] P1-1 generate_active_nodes.py:74-76 在线节点 <3 时 active[1]/active[2] IndexError 崩溃
- [ ] P1-2 update_status.py:84 history 含 None 时 sum() TypeError，状态更新整体中断
- [ ] P1-3 workflow `push --force-with-lease || push --force` 盲推兜底 + amend 机制压缩历史 + cleanup_workflow_runs 删历史运行记录
- [ ] P1-4 README 文案「不稳定=连续失败 1-2 次」与代码（1-28 次全标 unstable）矛盾，且硬编码数字
- [ ] P2-1 test_nodes.py:214 unstable 统计恒 0（死代码）；update_status.py summary offline 恒 0（死代码）
- [ ] P2-2 sync_nodes.py 429 重试块 ~25 行与主块逐字重复
- [ ] P2-3 unverified→online 计入 changes「recovered」，飞书推送噪音
- [ ] P2-4 avg_latency_ms 用截断前 history 计算（off-by-one）
- [ ] P2-5 cdn_raw 带宽测速 URL 拼接格式错（jsDelivr 需 /gh/ 前缀），带宽恒测不出
- [ ] P2-6 pending 新节点默认声明 supports 全五项未验证；generate_node_id 点/连字符归一存在 id 碰撞可能
- [ ] P2-7 五文件非原子写入，中途崩溃留半状态

## 实测复核（2026-11-30 第二轮，逐条 curl）
- active-nodes.json Top20 逐条实测：真代理 1/20（仅 v6.gh-proxy.org，实测 1141ms vs 榜单 81ms）。19 条返回 HTML 落地页 / 404 / 502。
- [ ] P0-4 `TEST_RELEASE_URL`（octocat/Hello-World v1.0.0 README.md）直连 GitHub 实测 404，`_try_url` 对 404 判失败；叠加 test_node「raw/release 任一成功即 online」→ release 通道从未被验证，「supports release」是空承诺（EmuHub 下载的恰是 release 资产）。
- [ ] P0-5 消费端缺陷（EmuHub-CN）：`effectiveNodes = remoteNodes ?: BUILTIN_NODES` 为全量替换，远程 20 假节点顶掉 6 个内置真节点；`MAX_ATTEMPTS=6` → 单次下载 6 次全给假站，真站轮不到，最后直连兜底（国内必挂）。
- 内置节点实测对照（raw / release 真资产）：gh-proxy.org ✅✅｜gh-proxy.com ✅✅｜ghfast.top ✅✅｜gh.idayer.com ✅✅｜gh.ddlc.top ✅✅｜ghproxy.net ✅ / ❌tunnel｜gh-proxy.net ❌502｜gh.con.sh ⚠️"Suspent due to abuse"。

## 生态调研补记（Go 类项目，非节点清单）
- namegenliang/gh-proxy Go，2025-06-18 建（release/archive 加速，已停更）
- WJQSERVER-STUDIO/ghproxy Go，740★（ghproxy-go 同作者 3★）
- sky22333/hubproxy Go，3027★（多合一加速，含 GitHub）
- idiomeo/gitsod Go，2025-07 建（clone/Release 加速）
- Blue-Mink/moo Go，2026-09 建（fnOS 应用中心，含 GitHub 加速）

## 全量实测结果（2026-11-30，1046 节点全扫）
- 真代理（返回 "Hello World!"）**69/1046 = 6.6%**，假/不通 977。数据存 `../mirrorhub-fullscan.json`
- active-nodes.json Top20 实测真代理 **1/20**（仅 v6.gh-proxy.org）——但池子里有 69 个可用入口，归并同族约 59 个不同入口
- 机理：真代理需回源 600–3300ms，假站 HTML 落地页 40–80ms；`active.sort(latency)` + `[:20]` 把真代理全挤出榜单
  → 修正 P0-1 结论：不是"库里全是假的"，是"真的验证不出来、也排不上去"；测速缺内容校验是根因，排序+截断是放大器
- EmuHub-CN 侧确认：`Accelerator.kt:113` 拉 active-nodes.json，AUTO 取延迟最低 → 落到假站 → 靠 BUILTIN_NODES 6 个内置节点兜底（实测 4 真：gh-proxy.org / gh-proxy.com / ghfast.top / gh.idayer.com）

## 未核实
- [ ] generate_readme.py 未读（README 数字口径来源未核）
- [ ] tmp-clean 分支内容未查；本地工作区(02affb3, 10-09) 与远端(460a919, 11-29) 已分叉，动 git 前先同步
- [ ] 上述延迟为云沙箱侧测得，国内真实速度需在目标网络复测
