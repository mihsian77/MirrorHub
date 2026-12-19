# 仓库结构

## 本阶段

```
platforms/<id>/platform.json   # 平台定义：域名、下载类型、URL 模板、搜索能力
data/<id>/                     # 该平台的正式数据文件
schemas/                       # 数据格式说明和 JSON Schema
scripts/                       # 同步、巡检、状态更新、生成脚本
client/                        # Android / CLI 客户端（本阶段不动）
docs/                          # 接入和格式文档
```

当前只有 `github` 平台启用。`platforms/github/platform.json` 是 GitHub 的平台元数据，`scripts/contract.py` 从它读取 URL 契约，避免模板在脚本里再维护一份。

## v1 兼容层

根目录的 `active-nodes.json`、`mirrors.json`、`bootstrap.json`、`nodes.json`、`status.json`、`pending.json`、`graveyard.json`、`changes.json`、`sources.json`、`active-nodes.sig` 继续保留，内容和 `data/github/` 下的正式文件保持一致。这样做是因为：

- 网页、旧客户端和外部接入方仍从根目录路径拉取；
- GitHub Pages 和 README 里的根目录链接保持可用；
- 现有生成、签名和巡检流程不因目录调整中断。

写入规则：脚本读写 `data/github/`；发布类文件由生成脚本同步一份到根目录。`test-results.json` 是巡检中间文件，放在 `data/github/` 并忽略提交。

后续新增平台时，先在 `platforms/<id>/platform.json` 登记平台定义，再增加对应 `data/<id>/` 和适配脚本；没有兼容层需求的新平台只写 `data/<id>/`。