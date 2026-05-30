## Why

开发者在评估一个开源项目时，需要手动查阅仓库的 Stars、Issues、README、技术栈等多个维度信息，耗时且容易遗漏关键信号。RepoInsight Agent 通过 AI Agent 自主调用 GitHub API 工具，一键生成结构化分析报告，让开发者在几秒内获得对任意 GitHub 仓库的全面评估。

## What Changes

- 新增一个基于 Spring AI Alibaba ReactAgent 的 GitHub 仓库分析 Agent
- URL 解析作为前置处理（非 Agent Tool），在 API 层从 URL 提取 owner 和 repo 后注入 Agent
- 新增 GitHub 仓库基础信息查询工具：获取 stars、forks、watchers、open issues、description、license、createdAt、updatedAt
- 新增仓库编程语言分布查询工具
- 新增 README 内容获取工具
- Agent 自主编排工具调用顺序，基于工具返回结果生成结构化分析报告
- 新增 REST API 接口 `POST /api/analyze` 用于触发分析
- 报告涵盖：项目基础概况、社区热度分析、技术栈分析、README 质量分析、项目活跃度分析、适用场景判断、学习或使用建议

## Capabilities

### New Capabilities

- `repo-info-fetcher`: 通过 GitHub REST API 获取仓库基础信息（stars、forks、watchers、open issues、description、license、createdAt、updatedAt）
- `repo-language-fetcher`: 获取仓库的编程语言分布数据
- `repo-readme-fetcher`: 获取仓库 README 文件内容（Markdown 原文）
- `repo-analysis-agent`: ReactAgent 主体，接收已解析的 owner/repo，自主编排工具调用，生成最终结构化分析报告
- `analysis-api`: REST API 接口层，接收用户请求，前置处理 URL 解析，触发 Agent 分析流程

### Modified Capabilities

<!-- 新项目，无现有能力需要修改 -->

## Impact

- **新增模块**: `com.repoinsight` 包结构（controller、agent、tool、config、model）
- **新增依赖**: Spring AI Alibaba Starter、Spring Web、GitHub REST API（通过 RestClient/WebClient 调用，无需额外 SDK）
- **API**: 新增 `POST /api/analyze` 端点
- **配置**: GitHub API Base URL、Token（可选，提升 API 限流上限）
- **无破坏性变更**: 全新项目，不影响现有系统
