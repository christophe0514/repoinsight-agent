# repo-analysis-agent

ReactAgent 主体，接收 GitHub URL，自主编排工具调用，生成最终结构化分析报告。

## ADDED Requirements

### Requirement: Agent 接收 owner/repo 并启动分析

系统 SHALL 将已解析的 owner 和 repo 传递给 ReactAgent（URL 解析已在 Controller 层前置完成），Agent 自主决定后续分析步骤。

#### Scenario: Agent 启动分析流程

- **WHEN** Agent 收到 `owner=spring-projects, repo=spring-boot`
- **THEN** Agent 开始 Thought→Action→Observation 循环，直接调用 `getRepoInfo` 等数据获取工具

### Requirement: Agent 自主编排工具调用顺序

系统 SHALL 允许 Agent 根据其推理自主决定工具调用的种类、顺序和是否需要重复调用，不硬编码调用流程。

#### Scenario: Agent 按常规顺序调用工具

- **WHEN** Agent 分析一个普通的公开仓库
- **THEN** Agent 通常在解析 URL 后依次调用 `getRepoInfo` → `getLanguages` → `getReadme`，但不强制该顺序

#### Scenario: Agent 根据中间结果调整策略

- **WHEN** Agent 获取仓库信息后发现该仓库没有 README
- **THEN** Agent 仍调用 `getReadme`，但根据空返回调整报告内容，标注"该项目未提供 README 文件"

### Requirement: Agent 生成结构化分析报告

系统 SHALL 要求 Agent 基于工具返回的数据生成包含以下维度的结构化分析报告：
- 项目基础概况（名称、描述、开源协议、创建时间等）
- 社区热度分析（Stars、Forks、Watchers、Open Issues 解读）
- 技术栈分析（编程语言分布、技术栈特征）
- README 质量分析（文档完整度、是否有安装指南、示例代码等）
- 项目活跃度分析（基于创建时间和最后更新时间）
- 适用场景判断（基于项目定位和技术栈推断）
- 学习或使用建议

#### Scenario: 生成完整分析报告

- **WHEN** Agent 成功获取所有数据
- **THEN** 返回包含所有 7 个维度的 JSON 格式报告，每个维度有对应的分析文本

#### Scenario: 部分数据缺失时生成报告

- **WHEN** 仓库没有 README 文件
- **THEN** 报告中的 README 质量分析标注"该项目未提供 README 文件"，其他维度正常填充

### Requirement: 报告输出格式

系统 SHALL 通过 System Prompt 约束 Agent 输出的 JSON Schema，确保报告结构稳定可解析。

#### Scenario: 报告符合 JSON Schema

- **WHEN** Agent 完成分析
- **THEN** 输出 JSON 对象，顶层包含 `summary` 字段（项目基础概况）、`communityAnalysis` 字段、`techStackAnalysis` 字段、`readmeQualityAnalysis` 字段、`activityAnalysis` 字段、`applicableScenarios` 字段、`recommendations` 字段

#### Scenario: 报告解析失败时的容错

- **WHEN** Agent 输出不符合 JSON Schema
- **THEN** 系统尝试从响应中提取 JSON 块并重新解析；提取失败则返回原始文本作为降级方案，标记 `format=raw`

### Requirement: Agent 超时控制

系统 SHALL 设置 Agent 整体执行超时时间为 60 秒，超时后返回已获取的部分信息和超时提示。

#### Scenario: Agent 执行超时

- **WHEN** Agent 执行时间超过 60 秒
- **THEN** 系统终止 Agent 执行，返回包含已获取数据部分报告和 "分析超时，部分数据可能未完全分析" 提示

### Requirement: System Prompt 设计

系统 SHALL 为 Agent 配置明确的 System Prompt，包含角色定义、工具使用指引、报告格式要求、错误处理策略、停止条件和输出约束。

#### Scenario: Agent 遵循 System Prompt

- **WHEN** Agent 启动
- **THEN** Agent 知晓其角色为"GitHub 仓库分析专家"，了解每个工具的用途，知道最终需要输出符合规范的 JSON 报告
- **AND** Agent 知晓当所有 3 个数据工具都返回后应立即生成报告，不得重复调用

### Requirement: Agent 错误处理与降级策略

系统 SHALL 在 System Prompt 中明确 Agent 对 Tool 返回错误的处理方式：当 Tool 返回以 `[ERROR]` 前缀标识的错误信息时，Agent SHALL 在报告中对应维度标注"数据获取失败"，不得重复调用同一工具超过 1 次（网络错误可重试 1 次），并继续分析其他可获取的维度。

#### Scenario: 仓库不存在时终止分析

- **WHEN** `getRepoInfo` 返回 `[ERROR] Repository not found: a/b`
- **THEN** Agent 在报告中标注仓库不存在
- **AND** Agent 终止后续工具调用，返回包含错误信息的不完整报告

#### Scenario: 部分数据获取失败时继续分析

- **WHEN** `getReadme` 返回 `[ERROR] Rate limit exceeded`
- **BUT** `getRepoInfo` 和 `getLanguages` 已成功
- **THEN** Agent 在 `readmeQualityAnalysis` 中标注"README 数据获取失败：API 限流"
- **AND** Agent 继续基于已有数据生成其他 6 个维度的分析
- **AND** Agent 不重复调用 getReadme

#### Scenario: 工具返回错误不污染报告

- **WHEN** 任何 Tool 返回错误信息
- **THEN** Agent SHALL NOT 将错误文本当作数据分析
- **AND** Agent SHALL NOT 在非对应维度中提及该错误

### Requirement: Agent 停止条件

系统 SHALL 在 System Prompt 中明确以下停止条件，防止 Agent 无限循环或浪费 Token：

1. 已调用 `getRepoInfo`、`getLanguages`、`getReadme` 三个工具后（无论各自成功或失败），立即生成报告，不得继续调用工具
2. `getRepoInfo` 返回仓库不存在时，立即终止并生成"仓库不存在"报告
3. 同一工具不得重复调用超过 1 次（仅网络超时类错误可重试 1 次）
4. 不得调用未在工具列表中注册的工具
5. 分析完成后直接输出 JSON 报告，不得追问用户或等待额外指令

#### Scenario: 数据齐全后停止

- **WHEN** Agent 已成功获取 repoInfo、languages、readme 三者
- **THEN** Agent 直接输出 JSON 报告，不再进行任何工具调用

#### Scenario: 仓库不存在时提前终止

- **WHEN** Agent 调用 `getRepoInfo` 返回仓库不存在
- **THEN** Agent 不再调用 `getLanguages` 和 `getReadme`
- **AND** Agent 直接输出包含错误信息的不完整报告
