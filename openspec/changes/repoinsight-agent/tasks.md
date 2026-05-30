# RepoInsight Agent - 实施任务清单

## 1. 项目初始化

- [ ] 1.1 使用 Spring Initializr 创建 Spring Boot 3.x 项目（JDK 17, Maven）
- [ ] 1.2 添加核心依赖：spring-ai-alibaba-starter、spring-boot-starter-web、spring-boot-starter-validation
- [ ] 1.3 创建包结构：controller、agent、tool、model/request、model/response、model/github、service、exception、config
- [ ] 1.4 配置 `application.yml`：GitHub API Base URL、DashScope API Key（通过 `spring.ai.dashscope` 前缀）、Agent 超时时间、模型参数（model、temperature）

## 2. 异常体系

- [ ] 2.1 创建 `GithubApiException`（extends RuntimeException，包含 HTTP 状态码字段）
- [ ] 2.2 创建 `RepoNotFoundException`、`RateLimitExceededException`、`GithubApiTimeoutException`（extends GithubApiException）
- [ ] 2.3 创建 `AnalysisTimeoutException`（extends RuntimeException）

## 3. 数据模型层

- [ ] 3.1 创建 `GithubRepoInfo` DTO（映射 GitHub `GET /repos/{owner}/{repo}` 响应的关键字段）
- [ ] 3.2 创建语言分布数据直接用 `Map<String, Long>`，无需包装 DTO（GitHub API 原生返回该类型）
- [ ] 3.3 创建 `GithubReadme` DTO（映射 GitHub Contents API 响应，含 content 和 encoding 字段）
- [ ] 3.4 创建分析请求 DTO `AnalysisRequest`（仅 `githubUrl` 字段，含 `@NotBlank` 校验）
- [ ] 3.5 创建分析报告响应 DTO `AnalysisResponse`：`success: boolean`, `data: AnalysisData`；`AnalysisData` 包含 `owner`、`repo`、`analyzedAt`（Instant）、`report`（`Map<String, Object>`，7 个维度不作为独立强类型 DTO）
- [ ] 3.6 创建 `ParsedUrl` 记录（`owner: String`, `repo: String`），供 URL 解析工具类返回

## 4. GitHub API 服务层

- [ ] 4.1 创建 `GithubApiService` 类，配置 `RestClient`，设置 `User-Agent` 请求头（GitHub API 要求）
- [ ] 4.2 实现 `fetchRepoInfo(owner, repo)` 方法：调用 `GET /repos/{owner}/{repo}`，返回 `GithubRepoInfo`；404 时抛出 `RepoNotFoundException`
- [ ] 4.3 实现 `fetchLanguages(owner, repo)` 方法：调用 `GET /repos/{owner}/{repo}/languages`，返回 `Map<String, Long>`；空仓库返回空 Map
- [ ] 4.4 实现 `fetchReadme(owner, repo)` 方法：调用 `GET /repos/{owner}/{repo}/readme`，Base64 解码 content，超过 8000 字符截断并标注；404 时返回 null
- [ ] 4.5 在 `GithubApiService` 中统一处理异常：403 → `RateLimitExceededException`、超时 → `GithubApiTimeoutException`、其他 5xx → `GithubApiException`

## 5. URL 解析工具类

- [ ] 5.1 创建 `UrlParser` 工具类（普通 Java 类，**非** `@Tool`）：正则解析 GitHub URL，提取 owner 和 repo
- [ ] 5.2 兼容多种 URL 格式：`https://github.com/o/r`、`github.com/o/r`、`.git` 后缀、子路径（blob、issues 等）
- [ ] 5.3 非 github.com 域名抛出 `IllegalArgumentException`，Controller 层转换为 400 响应

## 6. Agent Tool 实现

- [ ] 6.1 实现 `RepoInfoTool`（`@Tool` 注解）：调用 `GithubApiService.fetchRepoInfo()`，格式化为 Agent 友好的文本（键值对格式）；API 异常时返回 `[ERROR] <message>` 前缀的错误文本
- [ ] 6.2 实现 `LanguageTool`（`@Tool` 注解）：调用 `GithubApiService.fetchLanguages()`，计算百分比，按占比降序排序，格式化为列表文本
- [ ] 6.3 实现 `ReadmeTool`（`@Tool` 注解）：调用 `GithubApiService.fetchReadme()`，返回带仓库标题的 README 文本；null 时返回 "该项目未提供 README 文件"
- [ ] 6.4 在 `AppConfig` 中注册 3 个 Tool 类 Bean

## 7. Agent 配置与编排

- [ ] 7.1 编写 Agent System Prompt，包含以下要素：
  - 角色定义：GitHub 仓库分析专家
  - 3 个工具的用途和参数说明
  - 报告 7 维度要求与 JSON 输出格式
  - **错误处理策略**：Tool 返回 `[ERROR]` 前缀时，在报告对应维度标注"数据获取失败"，不重试超过 1 次，继续分析其他维度
  - **停止条件**：3 个工具全部调用后立即生成报告；仓库不存在时立即终止；同一工具不重复调用
  - 输出约束：直接输出 JSON，不追问、不等待
- [ ] 7.2 创建 `AgentConfig`：通过 `ChatModel` 接口注入（非 `DashScopeChatModel` 具体类），配置 `ReactAgent` Bean，注入 3 个 Tool
- [ ] 7.3 创建 `AgentOrchestrator` 服务：
  - 接收 `ParsedUrl`（owner/repo 已由 Controller 前置解析）
  - 将 owner/repo 注入 prompt
  - 调用 ReactAgent，设置 60 秒超时
  - 解析 Agent 返回的 JSON 文本为 `AnalysisResponse`
  - 内部使用 `Flux<String>` 收集 Agent 流式输出，为 v2 SSE 预留扩展点
- [ ] 7.4 实现 JSON 解析容错逻辑：提取 ```json 代码块、移除 Markdown 标记、解析失败时降级为 `{ "success": false, "format": "raw", "rawContent": "..." }`

## 8. REST API 层

- [ ] 8.1 创建 `AnalysisController`：注入 `UrlParser` 和 `AgentOrchestrator`
- [ ] 8.2 实现 `POST /api/analyze`：参数校验 → `UrlParser.parse()` → `AgentOrchestrator.analyze()` → 返回 `AnalysisResponse`
- [ ] 8.3 实现 `GET /api/health`：返回 `{ "status": "UP", "timestamp": "..." }`
- [ ] 8.4 实现全局异常处理 `GlobalExceptionHandler`：
  - 400: `IllegalArgumentException`、`MethodArgumentNotValidException`
  - 404: `RepoNotFoundException`
  - 429: `RateLimitExceededException`
  - 502: `GithubApiTimeoutException`
  - 504: `AnalysisTimeoutException`
  - 500: 其他未捕获异常
- [ ] 8.5 配置 `RestClient` 请求/响应日志（DEBUG 级别），便于开发阶段调试

## 9. 测试

- [ ] 9.1 编写 `UrlParser` 单元测试：覆盖 6 种 URL 格式（标准 HTTPS、无协议、.git 后缀、子路径、非 GitHub URL、不完整 URL）
- [ ] 9.2 编写 `GithubApiService` 集成测试（使用 WireMock）：模拟 GitHub API 正常响应、404、403、超时场景
- [ ] 9.3 编写 `RepoInfoTool`、`LanguageTool`、`ReadmeTool` 单元测试（Mock `GithubApiService`）：覆盖正常返回和错误返回
- [ ] 9.4 编写 `AnalysisController` 集成测试（`@WebMvcTest`）：验证请求校验、URL 解析失败 → 400、成功响应结构、各异常场景的 HTTP 状态码
- [ ] 9.5 编写 Agent 端到端测试（使用 `@SpringBootTest`，Mock GitHub API 响应）：完整分析一个已知仓库，验证 7 个维度均被填充
- [ ] 9.6 编写 Agent 错误降级测试：模拟 `getReadme` 返回 `[ERROR]`，验证 Agent 继续生成其他 6 个维度、不重试

## 10. 文档与收尾

- [ ] 10.1 编写 `README.md`：项目介绍、快速启动、API 文档（含 `POST /api/analyze` 和 `GET /api/health`）、配置说明
- [ ] 10.2 创建 `docker-compose.yml`（可选）：便于一键启动
- [ ] 10.3 创建示例请求 collection（如 Bruno/Postman 文件）
