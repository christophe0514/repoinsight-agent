# repo-language-fetcher

通过 GitHub REST API 获取仓库的编程语言分布。

## ADDED Requirements

### Requirement: 获取编程语言分布

系统 SHALL 通过 GitHub REST API (`GET /repos/{owner}/{repo}/languages`) 获取仓库的编程语言分布。

#### Scenario: 成功获取语言分布

- **WHEN** 系统调用 `getLanguages` 工具，传入 `owner=spring-projects`, `repo=spring-boot`
- **THEN** 返回包含语言名称和对应字节数的映射数据，如 `{ "Java": 8523400, "Kotlin": 234000, ... }`

#### Scenario: 仓库无语言数据

- **WHEN** 仓库没有代码文件
- **THEN** 返回空映射 `{}`，Agent 在报告中标注"无法获取语言分布数据"

### Requirement: 计算语言占比

系统 SHALL 将语言字节数转换为百分比占比，按占比从高到低排序，便于 Agent 分析技术栈。

#### Scenario: 计算语言百分比

- **WHEN** 仓库语言数据为 `{ "Java": 8000, "JavaScript": 2000 }`
- **THEN** 返回排序后的结果：`Java: 80.0%, JavaScript: 20.0%`

### Requirement: 返回数据格式化

系统 SHALL 将语言分布数据格式化为 Agent 友好的文本，列出每种语言及其占比。

#### Scenario: 格式化语言分布

- **WHEN** 获取到语言分布
- **THEN** 返回格式化文本，如 "编程语言分布：\n1. Java - 80.0%\n2. JavaScript - 20.0%"

### Requirement: 作为 Spring AI Tool 注册

系统 SHALL 将语言分布获取器注册为 Spring AI 的 `@Tool`，Agent 可通过函数调用使用。

#### Scenario: Agent 调用语言分布工具

- **WHEN** Agent 决定获取仓库语言分布
- **THEN** Agent 可调用 `getLanguages` 函数，传入 owner 和 repo，获得格式化的语言分布文本
