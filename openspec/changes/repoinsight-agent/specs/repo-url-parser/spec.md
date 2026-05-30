# repo-url-parser

解析 GitHub 仓库 URL，提取 owner 和 repository name。

## ADDED Requirements

### Requirement: 解析标准 GitHub HTTPS URL

系统 SHALL 解析标准的 `https://github.com/<owner>/<repo>` 格式 URL，提取 owner 和 repo 名称。

#### Scenario: 解析标准 HTTPS URL

- **WHEN** 用户输入 `https://github.com/spring-projects/spring-boot`
- **THEN** 系统返回 `owner=spring-projects`, `repo=spring-boot`

#### Scenario: 解析不含协议前缀的 URL

- **WHEN** 用户输入 `github.com/spring-projects/spring-boot`
- **THEN** 系统返回 `owner=spring-projects`, `repo=spring-boot`

### Requirement: 解析带 .git 后缀的 URL

系统 SHALL 解析以 `.git` 结尾的仓库 URL，正确去除后缀。

#### Scenario: 解析 .git 后缀 URL

- **WHEN** 用户输入 `https://github.com/spring-projects/spring-boot.git`
- **THEN** 系统返回 `owner=spring-projects`, `repo=spring-boot`

### Requirement: 解析带子路径的 URL

系统 SHALL 解析带有额外路径段的 GitHub URL（如指向特定文件或目录），仅提取 owner 和 repo。

#### Scenario: 解析指向文件的 URL

- **WHEN** 用户输入 `https://github.com/spring-projects/spring-boot/blob/main/README.md`
- **THEN** 系统返回 `owner=spring-projects`, `repo=spring-boot`

#### Scenario: 解析指向 Issue 的 URL

- **WHEN** 用户输入 `https://github.com/spring-projects/spring-boot/issues/1234`
- **THEN** 系统返回 `owner=spring-projects`, `repo=spring-boot`

### Requirement: 拒绝无效 URL

系统 SHALL 对无法解析为 GitHub 仓库的 URL 返回明确的错误信息。

#### Scenario: 输入非 GitHub URL

- **WHEN** 用户输入 `https://gitlab.com/group/project`
- **THEN** 系统返回错误信息 "Invalid GitHub URL: 仅支持 github.com 域名"

#### Scenario: 输入不完整的仓库 URL

- **WHEN** 用户输入 `https://github.com/owner-only`
- **THEN** 系统返回错误信息 "Invalid GitHub URL: 无法提取 owner 和 repo"

### Requirement: 作为 URL 解析工具类

系统 SHALL 将 URL 解析器实现为普通 Java 工具类，在 Controller/AgentOrchestrator 层前置调用（非 Agent Tool）。

#### Scenario: 前置调用 URL 解析

- **WHEN** Controller 收到分析请求
- **THEN** Controller 调用 `UrlParser.parse(githubUrl)` 获取 owner 和 repo
- **AND** 将解析结果注入 Agent 的 prompt，Agent 无需自行解析 URL

**说明**: URL 解析是确定性逻辑（纯正则匹配），不需要 Agent 的智能决策。将其作为前置步骤避免了不必要的 Thought→Action→Observation 轮回，节省 Token 和响应时间。如果解析失败，Controller 直接返回 400 错误，不进入 Agent 循环。
