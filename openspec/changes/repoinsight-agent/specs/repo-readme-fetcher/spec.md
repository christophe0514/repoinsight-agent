# repo-readme-fetcher

通过 GitHub REST API 获取仓库的 README 文件原始内容。

## ADDED Requirements

### Requirement: 获取 README 原始内容

系统 SHALL 通过 GitHub Contents API (`GET /repos/{owner}/{repo}/readme`) 获取仓库的 README 文件的原始 Markdown 内容。

#### Scenario: 成功获取 README 内容

- **WHEN** 系统调用 `getReadme` 工具，传入 `owner=spring-projects`, `repo=spring-boot`
- **THEN** 返回 README.md 的原始 Markdown 文本内容（Base64 解码后）

#### Scenario: 仓库无 README 文件

- **WHEN** 仓库不存在 README.md 或 README 文件
- **THEN** 返回空内容，Agent 在报告中标注"该项目未提供 README 文件"

### Requirement: README 内容截断

系统 SHALL 在 README 内容超过 8000 字符时进行截断，添加截断提示，避免超过 LLM 上下文窗口。

#### Scenario: README 内容过长

- **WHEN** README 内容超过 8000 字符
- **THEN** 返回前 8000 字符，末尾附注 `[README 内容已截断，原始长度: XXXX 字符]`

#### Scenario: README 内容较短

- **WHEN** README 内容不超过 8000 字符
- **THEN** 返回完整内容，不添加截断提示

### Requirement: 返回数据格式化

系统 SHALL 在 README 内容前附加仓库标识信息，便于 Agent 理解上下文。

#### Scenario: 格式化 README 返回

- **WHEN** 获取到 README 内容
- **THEN** 返回格式为 "## README of owner/repo\n\n<readme 内容>" 的文本

### Requirement: 作为 Spring AI Tool 注册

系统 SHALL 将 README 内容获取器注册为 Spring AI 的 `@Tool`，Agent 可通过函数调用使用。

#### Scenario: Agent 调用 README 工具

- **WHEN** Agent 决定获取仓库 README
- **THEN** Agent 可调用 `getReadme` 函数，传入 owner 和 repo，获得格式化的 README 内容文本
