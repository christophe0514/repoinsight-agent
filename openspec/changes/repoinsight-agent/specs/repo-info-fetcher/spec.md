# repo-info-fetcher

通过 GitHub REST API 获取仓库的基础信息。

## ADDED Requirements

### Requirement: 获取仓库基础信息

系统 SHALL 通过 GitHub REST API (`GET /repos/{owner}/{repo}`) 获取仓库的基础信息。

#### Scenario: 成功获取仓库信息

- **WHEN** 系统调用 `getRepoInfo` 工具，传入 `owner=spring-projects`, `repo=spring-boot`
- **THEN** 返回包含以下字段的结构化数据：`name`, `fullName`, `description`, `stars`, `forks`, `watchers`, `openIssues`, `language`, `license`, `createdAt`, `updatedAt`, `topics`

#### Scenario: 仓库不存在

- **WHEN** 系统调用 `getRepoInfo` 工具查询一个不存在的仓库
- **THEN** 返回错误信息 "Repository not found: owner/repo"

### Requirement: License 信息提取

系统 SHALL 从 GitHub API 返回的 license 对象中提取 SPDX 标识符和名称。

#### Scenario: 仓库有 License

- **WHEN** 仓库配置了 MIT License
- **THEN** 返回 `license.spdxId=MIT`, `license.name=MIT License`

#### Scenario: 仓库无 License

- **WHEN** 仓库未配置 License
- **THEN** 返回 `license=null`，Agent 在报告中标注"未声明开源协议"

### Requirement: 返回数据格式化

系统 SHALL 将 GitHub API 原始 JSON 转换为 Agent 友好的结构化文本，便于 LLM 理解和使用。

#### Scenario: 格式化返回结果

- **WHEN** 获取到仓库信息
- **THEN** 返回格式化文本，包含字段名和对应值，如 "Stars: 35000, Forks: 12000, ..."（保留数值和文本标签）

### Requirement: 作为 Spring AI Tool 注册

系统 SHALL 将仓库信息获取器注册为 Spring AI 的 `@Tool`，Agent 可通过函数调用使用。

#### Scenario: Agent 调用仓库信息工具

- **WHEN** Agent 决定获取仓库基础信息
- **THEN** Agent 可调用 `getRepoInfo` 函数，传入 owner 和 repo，获得格式化的仓库基础信息文本
