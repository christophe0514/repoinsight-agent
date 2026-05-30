## Context

RepoInsight Agent 是一个全新的 Spring Boot 3.x 项目，基于 Spring AI Alibaba 的 ReactAgent 实现。系统接收用户输入的 GitHub 仓库 URL，由 AI Agent 自主判断并调用预注册的 Tool 来获取仓库数据，最终生成结构化的分析报告。当前为第一版，聚焦于基础信息获取和分析报告生成，不涉及持久化存储和历史记录。

- **约束**: JDK 17、Spring Boot 3.x、Spring AI Alibaba（DashScope 灵积模型服务）、GitHub REST API（无需 Token 即可访问公开仓库，但有 60 次/小时的限流上限）
- **无现有系统**: 从零开始构建

## Goals / Non-Goals

**Goals:**
- 提供 `POST /api/analyze` 接口，接收 GitHub URL 并返回结构化分析报告
- Agent 自主决策分析步骤，不硬编码工具调用顺序
- 4 个 Tool 覆盖 GitHub 仓库的核心信息维度
- 分析报告采用结构化 JSON 格式，前端可直接渲染
- 支持可选的 GitHub Personal Access Token 配置以提升 API 调用频率上限

**Non-Goals:**
- 不实现用户认证与授权系统
- 不实现分析历史持久化（第二版规划）
- 不分析私有仓库（需要 OAuth 授权流程）
- 不分析仓库代码质量（需要克隆仓库并解析源码）
- 不分析 Pull Request / Issue 内容细节
- 不支持批量仓库对比

## Decisions

### 1. 选择 ReactAgent 而非 ToolCallingAgent

**决策**: 使用 Spring AI Alibaba 的 ReactAgent（ReAct 模式）。

**理由**: ReactAgent 采用 Thought → Action → Observation 循环，Agent 在每一步都自主判断是否需要调用工具、调用哪个工具。相比 ToolCallingAgent，ReactAgent 在需要多步推理的场景中表现更优——比如分析完基础信息后，发现 README 很长需要分段处理，或者发现仓库没有 README 时需要调整报告结构。这种灵活性是本项目核心价值。

**替代方案**: ToolCallingAgent 更适合单轮或固定流程的工具调用，无法体现 Agent 的自主决策能力。

**扩展预留**: `AgentOrchestrator` 内部调用 ReactAgent 后返回结果，其方法签名第一版为同步 `AnalysisResponse analyze(String githubUrl)`。v2 若需支持 SSE 流式返回，可将内部实现改为返回 `Flux<AnalysisEvent>` 并在 Controller 层暴露为 `SseEmitter`，无需重写工具层和 Agent 配置。

### 2. GitHub API 调用方式：RestClient + 手动序列化

**决策**: 使用 Spring 6 的 RestClient 直接调用 GitHub REST API，不引入第三方 GitHub SDK。

**理由**:
- 只需要访问 3 个公开 API 端点（repo info、languages、readme），引入完整 SDK 过于重量级
- Github REST API v3 返回 JSON，使用 Jackson 手动映射到 DTO 即可
- 避免第三方 SDK 的版本兼容问题和额外学习成本

**替代方案**: GitHub Java SDK（如 org.kohsuke:github-api）功能全面但依赖庞大，不适合只需要 3 个 API 调用的场景。

### 3. README 内容获取策略

**决策**: 调用 GitHub Contents API 获取 README.md 的原始内容（Base64 解码），不做 Markdown 渲染。

**理由**: Agent 需要分析 README 的原始内容来判断质量（是否有安装说明、是否有示例代码等），渲染后的 HTML 会丢失语义信息。Content API 返回 Base64 编码的原始内容，解码后直接传给 LLM。

### 4. 分析报告结构设计

**决策**: 报告采用固定 JSON Schema，由 Agent 填充各字段。Java 侧使用 `Map<String, Object>` 接收 report 内容，不定义 7 个维度的强类型子 DTO。

**理由**: 前端需要稳定的数据结构来渲染报告。通过 System Prompt 约束 Agent 按指定格式输出 JSON。但 report 内部的 7 个维度值（如 `interpretation`、`scenarios`）均为 Agent 生成的自由文本，Java 类型系统无法验证其语义正确性——强类型 DTO 提供的「类型安全」是伪安全感。使用 `Map` 接收 report 后：
- 新增维度只需修改 System Prompt，无需改 Java 代码
- 维度缺失时自动降级（Map.get 返回 null），不会被 Jackson 反序列化报错阻塞
- 减少 7 个不必要的 DTO 类，降低维护成本

顶层字段（`owner`、`repo`、`analyzedAt`、`success`）仍使用强类型 record，因为它们是服务端确定性计算的值。

**替代方案**: 7 个维度的强类型 DTO——在第一版中引入了 9 个 Java 类，且字段内容均为 LLM 生成，类型的「结构化约束」作用有限。

### 5. 模型服务选择

**决策**: 使用 DashScope（灵积）的 Qwen 系列模型作为默认 LLM。通过 Spring AI 的 `ChatModel` 接口注入（非具体实现类），模型选择和参数外部化到 `application.yml`。

**理由**: Spring AI Alibaba 对 DashScope 有原生集成，Qwen 模型在中文场景表现优秀，且 DashScope 提供免费的调用额度适合开发阶段。通过 `ChatModel` 接口编程 + yml 配置驱动，切换模型（如 OpenAI、DeepSeek）仅需修改配置文件，`AgentConfig` 无需任何代码变更。

### 6. 项目包结构设计

**决策**: 按职责分层，不按功能分包。

```
com.repoinsight
├── controller          # REST 接口层
│   └── AnalysisController
├── agent               # Agent 配置与编排
│   ├── AgentConfig     # ReactAgent Bean 配置
│   └── AgentOrchestrator # 入口：前置 URL 解析，封装 Agent 调用
├── tool                # Agent 可调用的 Tool 实现
│   ├── RepoInfoTool    # 依赖 GithubApiService
│   ├── LanguageTool    # 依赖 GithubApiService
│   └── ReadmeTool      # 依赖 GithubApiService
├── model               # 数据模型
│   ├── request         # 请求 DTO
│   ├── response        # 响应 DTO（报告结构）
│   └── github          # GitHub API 响应 DTO
├── service             # 业务服务（调用 GitHub API）
│   └── GithubApiService
├── exception           # 自定义异常
│   ├── GithubApiException
│   ├── RepoNotFoundException
│   ├── RateLimitExceededException
│   └── AnalysisTimeoutException
└── config              # 应用配置
    └── AppConfig
```

**依赖关系**: `controller → agent → tool → service`（Tool 通过 Service 获取数据，Agent 调用 Tool）

### 7. GitHub API 速率限制应对

**决策**: 实现简单的响应头检查 + 友好错误提示。

**理由**: 第一版不引入复杂的限流策略（如令牌桶、缓存）。当 GitHub API 返回 403 + rate limit exceeded 时，Agent 应能识别并告知用户等待或配置 Token。

## Risks / Trade-offs

- **[风险] LLM 响应不稳定**: Agent 输出格式可能偏离预期的 JSON Schema → 通过 System Prompt 严格约束 + 响应后解析验证 + 解析失败时重试一次
- **[风险] GitHub API 限流**: 未配置 Token 时每小时仅 60 次请求 → 在报告中提示用户配置 Token 可获得更高调用频率；每次分析最多调用 3 次 API，单个用户 1 小时内可分析约 20 个仓库
- **[风险] README 内容过大**: 部分仓库 README 可能超过 LLM 上下文窗口 → 设置 README 内容截断上限（如 8000 字符），并在分析中注明"README 已截断"
- **[风险] GitHub URL 格式多样**: 用户可能输入 `github.com/owner/repo`、`https://github.com/owner/repo`、`https://github.com/owner/repo.git` 等 → URL 解析 Tool 需兼容多种格式
- **[权衡] 不引入缓存**: 对同一仓库的重复分析会重复调用 GitHub API → 第一版优先保证数据实时性，后续版本可引入短期缓存

## Open Questions

1. **是否需要在报告中增加"与其他同类仓库的对比"？** → 第一版不做，后续可通过 GitHub Search API 查找同类仓库
2. **分析超时时间设置？** → 建议 60 秒（Agent 推理 + API 调用），后续根据实际耗时调整
3. **是否需要流式返回（SSE）？** → 第一版使用同步返回，第二版考虑流式以改善等待体验
