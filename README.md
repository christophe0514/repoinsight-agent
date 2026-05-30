# GitHub 仓库分析 Agent

基于 AI Agent 的 GitHub 仓库智能分析工具。输入一个 GitHub 仓库地址，Agent 自主调用工具获取数据，生成结构化 7 维度分析报告。

## 架构

```
用户 → Controller → ApplicationService → Agent → Tool → GitHub REST API
```

### 核心原则

> **Service 调 Agent，Agent 调 Tool，Tool 调 GitHub API。**

- **Controller**（`RepoAnalyzeController`）：接收 HTTP 请求、参数校验、返回 SSE 流式或同步响应。不包含业务逻辑。
- **ApplicationService**（`RepoAnalyzeService`）：解析 GitHub URL（确定性前置处理）、委托 Agent、解析 JSON 报告。编排但不直接调用 GitHub API。
- **Agent**（`ReactGitHubRepoAgent`）：基于 ReAct 模式的 ReactAgent，自主决定调用哪些工具，根据工具返回结果生成最终分析报告。
- **Tool**（3 个 `@Tool` 注解类）：`GitHubRepositoryTool`、`GitHubLanguageTool`、`GitHubReadmeTool`。各自封装一个 GitHub API 端点。失败时返回 `[ERROR]` 前缀信息供 Agent 识别处理。
- **GitHubApiClient**：Spring 6 RestClient 封装 GitHub REST API v3，处理认证、错误状态映射、README Base64 解码和截断。

### Agent 工作流程（ReAct 模式 — SSE 流式可见）

```
思考 → 行动 → 观察 → 思考 → 行动 → 观察 → ... → 最终答案
   ↓      ↓       ↓
 SSE块  SSE块   SSE块   （全部实时推送给客户端）
```

1. Agent 收到 `owner` 和 `repo`（URL 已由 Service 前置解析）
2. Agent **先思考**下一步做什么（流式可见）
3. Agent 调用 `getRepoInfo` → 工具结果可见（流式）
4. Agent 调用 `getLanguages` → 语言分布可见（流式）
5. Agent 调用 `getReadme` → README 内容可见（流式）
6. Agent 生成最终 JSON 报告（逐 token 流式输出）
7. 如果工具返回 `[ERROR]`，Agent 记录错误并继续（流中可见）
8. 分析完成 → `event: done`

### 工具清单

| 工具 | GitHub API | 说明 |
|------|-----------|------|
| `getRepoInfo(owner, repo)` | `GET /repos/{owner}/{repo}` | Star数、Fork数、Watcher数、Open Issues、描述、协议、日期、Topics |
| `getLanguages(owner, repo)` | `GET /repos/{owner}/{repo}/languages` | 编程语言分布及百分比 |
| `getReadme(owner, repo)` | `GET /repos/{owner}/{repo}/readme` | README 内容（Markdown，超出 8000 字符截断） |

> **注意**：URL 解析不作为 Agent Tool。它是确定性逻辑，由 Service 在 Agent 循环之前完成，节省 Token 和响应时间。

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.8+
- 阿里云 DashScope API Key（[控制台获取](https://dashscope.console.aliyun.com/)）
- （可选）GitHub Personal Access Token 提升 API 调用频率上限

### 配置

设置 DashScope API Key 环境变量：

```bash
export DASHSCOPE_API_KEY=你的-api-key
```

或在 `src/main/resources/application.yml` 中配置：

```yaml
spring:
  ai:
    dashscope:
      api-key: 你的-api-key
```

### 构建运行

```bash
# 构建
mvn clean package

# 运行
mvn spring-boot:run
```

### 测试

```bash
mvn clean test
```

## API 参考

### SSE 流式分析（主接口）

```http
POST /api/repos/analyze
Content-Type: application/json
Accept: text/event-stream

{
  "githubUrl": "https://github.com/spring-projects/spring-boot"
}
```

**响应（200 OK，SSE 流）：**

服务器持续推送 SSE 事件，展示 Agent 完整 ReAct 循环：

```
event: analysis_chunk
data: 首先，我需要获取仓库的基础信息...

event: analysis_chunk
data: 正在调用工具 getRepoInfo，参数：owner=spring-projects, repo=spring-boot...

event: analysis_chunk
data: === 仓库基础信息 ===
Star 数: 35000
Fork 数: 12000
...

event: analysis_chunk
data: {"summary":{"name":"spring-boot",...},...}

event: done
data: {"status":"已完成"}
```

**SSE 事件说明：**

| 事件 | 说明 |
|------|------|
| `analysis_chunk` | Agent 输出片段：推理、工具调用、观察结果、报告 JSON |
| `error` | 分析失败，data 中包含错误信息 |
| `done` | 分析成功完成 |

**支持的 URL 格式：**
- `https://github.com/owner/repo`
- `github.com/owner/repo`
- `https://github.com/owner/repo.git`
- `https://github.com/owner/repo/blob/main/README.md`

### 同步分析（降级接口）

```http
POST /api/repos/analyze-sync
Content-Type: application/json

{
  "githubUrl": "https://github.com/spring-projects/spring-boot"
}
```

**响应（200 OK）：**

```json
{
  "success": true,
  "message": "分析完成",
  "data": {
    "owner": "spring-projects",
    "repo": "spring-boot",
    "analyzedAt": "2025-12-01T10:30:00Z",
    "report": {
      "summary": {
        "name": "spring-boot",
        "fullName": "spring-projects/spring-boot",
        "description": "Spring Boot 帮助你创建独立的、生产级的应用...",
        "license": "Apache-2.0",
        "createdAt": "2013-03-01T00:00:00Z",
        "updatedAt": "2025-12-01T00:00:00Z",
        "defaultBranch": "main",
        "visibility": "public"
      },
      "communityAnalysis": {
        "stars": 35000,
        "forks": 12000,
        "watchers": 800,
        "openIssues": 500,
        "interpretation": "该项目拥有极其活跃的社区..."
      },
      "techStackAnalysis": {
        "languages": ["Java: 85.0%", "Kotlin: 10.0%", "Groovy: 5.0%"],
        "primaryLanguage": "Java",
        "interpretation": "以 Java 为主的项目..."
      },
      "readmeQualityAnalysis": {
        "hasReadme": true,
        "interpretation": "README 文档详尽，包含清晰的安装指南..."
      },
      "activityAnalysis": {
        "createdAt": "2013-03-01T00:00:00Z",
        "updatedAt": "2025-12-01T00:00:00Z",
        "interpretation": "持续维护超过 10 年..."
      },
      "applicableScenarios": {
        "scenarios": ["微服务开发", "企业级 Java 应用"],
        "interpretation": "适用于任何 Java 后端项目..."
      },
      "recommendations": {
        "forLearning": "非常适合学习 Spring 生态系统...",
        "forProduction": "生产就绪，社区支持强大..."
      }
    }
  },
  "timestamp": "2025-12-01T10:30:02Z"
}
```

**错误响应：**

| 状态码 | 场景 | 示例 |
|--------|------|------|
| 400 | URL 无效或缺失 | `{"success":false, "message":"无效的 GitHub URL..."}` |
| 404 | 仓库不存在 | `{"success":false, "message":"仓库不存在: a/b"}` |
| 429 | GitHub API 限流 | `{"success":false, "message":"GitHub API 调用次数已达上限..."}` |
| 502 | GitHub API 不可达 | `{"success":false, "message":"无法访问 GitHub API..."}` |
| 504 | 分析超时（60s） | `{"success":false, "message":"分析超时..."}` |

### 健康检查

```http
GET /api/repos/health
```

```json
{
  "success": true,
  "message": "服务正常",
  "data": { "status": "UP" },
  "timestamp": "2025-12-01T10:30:00Z"
}
```

## 项目结构

```
repoinsight-agent/
├── pom.xml
├── README.md
├── frontend/                                    # Vue 前端
└── src/
    ├── main/java/com/example/repoagent/
    │   ├── RepoAgentApplication.java            # 应用入口
    │   ├── interfaces/
    │   │   └── RepoAnalyzeController.java       # REST API（SSE 流式 + 同步 + 健康检查）
    │   ├── application/
    │   │   └── RepoAnalyzeService.java          # 编排：URL解析 → Agent → JSON解析
    │   ├── agent/
    │   │   ├── GitHubRepoAgent.java             # Agent 接口
    │   │   ├── ReactGitHubRepoAgent.java        # ReactAgent 实现（中文 System Prompt）
    │   │   └── AgentConfig.java                 # Tool 注册 + ChatModel 配置
    │   ├── tool/
    │   │   ├── GitHubRepoParseTool.java         # URL 解析（非 @Tool，前置调用）
    │   │   ├── GitHubRepositoryTool.java        # @Tool: 仓库基础信息
    │   │   ├── GitHubLanguageTool.java          # @Tool: 语言分布
    │   │   └── GitHubReadmeTool.java            # @Tool: README 内容
    │   ├── infrastructure/github/
    │   │   └── GitHubApiClient.java             # RestClient 封装 GitHub API v3
    │   ├── dto/
    │   │   ├── AnalyzeRequest.java              # 请求 DTO
    │   │   ├── AnalyzeResponse.java             # 响应 DTO
    │   │   └── ParsedUrl.java                   # URL 解析结果
    │   └── common/
    │       ├── ApiResponse.java                 # 统一响应包装
    │       ├── BusinessException.java           # 异常体系
    │       └── GlobalExceptionHandler.java      # 全局异常处理
    └── test/java/com/example/repoagent/
        ├── common/ApiResponseTest.java
        ├── interfaces/RepoAnalyzeControllerTest.java
        ├── tool/GitHubRepoParseToolTest.java
        └── tool/GitHubRepositoryToolTest.java
```

## 技术栈

- **JDK 17**
- **Spring Boot 3.3.x**
- **Spring AI Alibaba**（DashScope + ReactAgent）
- **Spring Web**（REST API + SSE）
- **Spring Bean Validation**
- **Jackson**（JSON 处理）
- **RestClient**（GitHub API HTTP 客户端）
- **Reactor**（响应式流）

## 设计决策

详见 `openspec/changes/repoinsight-agent/design.md`：
- 为什么选择 ReactAgent 而非 ToolCallingAgent
- 为什么 URL 解析作为前置步骤而非 Agent Tool
- 为什么报告使用 `Map<String, Object>` 而非强类型子 DTO
- `[ERROR]` 前缀协议的错误处理策略
- Agent 停止条件和超时策略
