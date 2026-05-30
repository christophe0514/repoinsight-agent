# analysis-api

REST API 接口层，接收用户请求、前置 URL 解析，触发 Agent 分析流程。

## ADDED Requirements

### Requirement: 前置 URL 解析

系统 SHALL 在进入 Agent 循环之前完成 GitHub URL 解析，提取 owner 和 repo。URL 解析为确定性逻辑（正则匹配），不作为 Agent Tool。

#### Scenario: URL 解析成功

- **WHEN** 客户端发送 `POST /api/analyze`，请求体为 `{ "githubUrl": "https://github.com/spring-projects/spring-boot" }`
- **THEN** Controller 调用 `UrlParser.parse()` 获得 `owner=spring-projects, repo=spring-boot`
- **AND** 将 owner/repo 注入 Agent prompt，启动分析

#### Scenario: URL 解析失败

- **WHEN** 客户端发送无法解析的 URL（如 `https://gitlab.com/group/project`）
- **THEN** 系统返回 HTTP 400，不进入 Agent 循环
- **AND** 错误信息说明支持的 URL 格式

### Requirement: 提供仓库分析 HTTP 接口

系统 SHALL 提供 `POST /api/analyze` 端点，接收 GitHub 仓库 URL 并返回分析报告。

#### Scenario: 成功触发分析

- **WHEN** 客户端发送 `POST /api/analyze`，请求体为 `{ "githubUrl": "https://github.com/spring-projects/spring-boot" }`
- **THEN** 系统返回 HTTP 200，响应体包含分析报告 JSON，内容包含项目基础概况等 7 个维度

#### Scenario: 请求体缺少 githubUrl 字段

- **WHEN** 客户端发送 `POST /api/analyze`，请求体为空或不含 `githubUrl`
- **THEN** 系统返回 HTTP 400，错误信息 `{"error": "githubUrl is required"}`

### Requirement: 请求参数校验

系统 SHALL 对 `githubUrl` 进行基本格式校验（非空、包含 github.com）。

#### Scenario: githubUrl 为空字符串

- **WHEN** 客户端发送 `POST /api/analyze`，请求体为 `{ "githubUrl": "" }`
- **THEN** 系统返回 HTTP 400，错误信息 `{"error": "githubUrl must not be blank"}`

#### Scenario: githubUrl 不是 GitHub URL

- **WHEN** 客户端发送 `POST /api/analyze`，请求体为 `{ "githubUrl": "not-a-url" }`
- **THEN** 系统返回 HTTP 400，错误信息包含格式说明

### Requirement: 分析超时返回

系统 SHALL 在 Agent 分析超过 60 秒时返回 504 Gateway Timeout。

#### Scenario: 分析超时

- **WHEN** Agent 分析时间超过 60 秒
- **THEN** 系统返回 HTTP 504，错误信息 `{"error": "analysis timed out after 60 seconds", "partialResult": "..."}`

### Requirement: GitHub API 异常处理

系统 SHALL 在 GitHub API 返回错误时提供友好的错误信息，不暴露原始异常堆栈。

#### Scenario: GitHub API 限流

- **WHEN** GitHub API 返回 403 rate limit exceeded
- **THEN** 系统返回 HTTP 429，错误信息 `{"error": "GitHub API rate limit exceeded. Please configure a personal access token or try again later."}`

#### Scenario: GitHub API 不可达

- **WHEN** GitHub API 超时或网络不可达
- **THEN** 系统返回 HTTP 502，错误信息 `{"error": "Unable to reach GitHub API. Please check your network or try again later."}`

### Requirement: 响应数据结构

系统 SHALL 返回固定结构的分析报告 JSON。顶层字段（`owner`、`repo`、`analyzedAt`、`success`）为服务端确定性计算的值，使用强类型；`report` 内部 7 个维度使用 `Map<String, Object>` 接收，具体内容由 Agent 的 System Prompt 约束，不在 Java 层定义维度的强类型子 DTO。

#### Scenario: 分析成功返回完整报告

- **WHEN** 分析成功完成
- **THEN** 响应体包含以下结构：
  ```json
  {
    "success": true,
    "data": {
      "owner": "spring-projects",
      "repo": "spring-boot",
      "analyzedAt": "2026-05-31T10:30:00Z",
      "report": {
        "summary": { "name": "...", "description": "...", "license": "..." },
        "communityAnalysis": { "stars": 35000, "forks": 12000, "interpretation": "..." },
        "techStackAnalysis": { "languages": [...], "interpretation": "..." },
        "readmeQualityAnalysis": { "hasReadme": true, "interpretation": "..." },
        "activityAnalysis": { "createdAt": "...", "updatedAt": "...", "interpretation": "..." },
        "applicableScenarios": { "scenarios": [...], "interpretation": "..." },
        "recommendations": { "forLearning": "...", "forProduction": "..." }
      }
    }
  }
  ```
  **注意**: `report` 内部字段为 Agent 生成的动态内容，Java 侧使用 `Map<String, Object>` 接收，不做 7 个维度的强类型 DTO 定义。

### Requirement: 健康检查端点

系统 SHALL 提供 `GET /api/health` 端点，用于部署探活和监控。

#### Scenario: 健康检查成功

- **WHEN** 客户端发送 `GET /api/health`
- **THEN** 系统返回 HTTP 200，响应体为 `{ "status": "UP", "timestamp": "2026-05-31T10:30:00Z" }`
