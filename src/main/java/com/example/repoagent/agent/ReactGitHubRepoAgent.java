package com.example.repoagent.agent;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * 基于 ReactAgent 的 GitHub 仓库分析实现。
 * 采用 ReAct（推理 + 行动）模式，自主决定调用哪些工具以及调用顺序。
 * <p>
 * 架构：Service → Agent → Tool → GitHub API
 */
@Component
public class ReactGitHubRepoAgent implements GitHubRepoAgent {

    private static final Logger log = LoggerFactory.getLogger(ReactGitHubRepoAgent.class);

    private final ReactAgent agent;

    public ReactGitHubRepoAgent(ChatModel chatModel, ToolCallback[] toolCallbacks) {
        this.agent = ReactAgent.builder()
                .name("github-repo-analyzer")
                .model(chatModel)
                .systemPrompt(SYSTEM_PROMPT)
                .tools(toolCallbacks)
                .build();
        log.info("ReactGitHubRepoAgent 初始化完成，已注册 {} 个工具", toolCallbacks.length);
    }

    @Override
    public String analyze(String owner, String repo) {
        String prompt = buildPrompt(owner, repo);
        log.info("开始分析仓库 {}/{}", owner, repo);

        try {
            AssistantMessage response = agent.call(prompt);
            String result = response.getText();
            log.info("仓库 {}/{} 分析完成（{} 字符）", owner, repo, result.length());
            return result;
        } catch (Exception e) {
            log.error("仓库 {}/{} 分析失败", owner, repo, e);
            throw new RuntimeException("Agent 分析失败: " + e.getMessage(), e);
        }
    }

    @Override
    public Flux<String> stream(String owner, String repo) {
        String prompt = buildPrompt(owner, repo);
        log.info("开始流式分析仓库 {}/{}", owner, repo);

        return Flux.defer(() -> {
            try {
                return agent.stream(prompt)
                        .map(this::extractText)
                        .filter(text -> !text.isEmpty());
            } catch (Exception e) {
                return Flux.error(new RuntimeException("Agent 流式分析失败: " + e.getMessage(), e));
            }
        })
                .doOnSubscribe(s -> log.info("流式分析已连接 {}/{}", owner, repo))
                .doOnComplete(() -> log.info("流式分析已完成 {}/{}", owner, repo))
                .doOnError(e -> log.error("流式分析出错 {}/{}", owner, repo, e));
    }

    /**
     * 从 Agent 流式输出中提取真正的文本内容。
     * <p>
     * agent.stream() 返回的对象可能是 StreamingOutput（包含 chunk/message 文本）
     * 或 NodeOutput（图谱节点事件，无文本）。直接 toString() 会 dump 整个内部状态。
     */
    private String extractText(Object output) {
        if (output instanceof StreamingOutput so) {
            // chunk 是流式文本片段（token-by-token）
            if (so.chunk() != null && !so.chunk().isBlank()) {
                return so.chunk();
            }
            // message 是完整的消息对象，提取文本内容
            if (so.message() != null) {
                return so.message().getText();
            }
        }
        // NodeOutput 和其他内部事件：无面向用户的文本，跳过
        return "";
    }

    private String buildPrompt(String owner, String repo) {
        return "请分析以下 GitHub 仓库：" + owner + "/" + repo + "。\n\n"
                + "按照系统提示词中的步骤收集数据并生成分析报告。";
    }

    /**
     * Agent 系统提示词——定义角色、工具、工作流、错误处理、停止条件及输出格式。
     * <p>
     * 使用中文提示词，Agent 将输出中文分析报告。
     */
    private static final String SYSTEM_PROMPT = """
            你是一名资深的 GitHub 仓库分析专家。你的工作风格是：先调用工具收集数据，然后用自然流畅的中文撰写一份专业的分析报告。

            ## 可用工具

            1. **getRepoInfo(owner, repo)** — 获取仓库基础信息（Star/Fork/Watcher/Issue 数量、描述、协议、时间等）。**必须首先调用。**
            2. **getLanguages(owner, repo)** — 获取编程语言分布及占比。
            3. **getReadme(owner, repo)** — 获取 README 文档内容。

            ## 工作流程

            1. 首先调用 getRepoInfo。如果仓库不存在则停止，告知用户仓库不存在。
            2. 然后调用 getLanguages。
            3. 然后调用 getReadme。
            4. 三个工具都调用完毕后，**撰写一份完整的分析报告并附上 JSON 数据**。严禁重复调用工具。

            ## 输出格式（严格遵循）

            你的回复由两部分组成，按顺序输出：

            ### 第一部分：分析报告正文
            用自然流畅的中文撰写一份完整的分析报告，包括以下段落：
            - 项目概述（一句话说清楚这是什么项目）
            - 社区热度评估（基于 Star/Fork/Watcher/Issue 数据解读项目影响力）
            - 技术栈解读（主要语言、技术构成、技术栈成熟度）
            - 文档质量评价（README 是否完善、有无安装指南和示例）
            - 活跃度评估（项目维护状态、更新频率、社区活跃程度）
            - 适用场景与建议（适合什么场景使用、是否推荐学习、是否适合生产环境）
            - 综合评分（从社区热度、技术栈、文档、活跃度、生产就绪五个维度打分并给出总分）

            写作要求：
            - 用段落文字，不要用列表或 bullet point
            - 不要直接复制粘贴工具返回的原始数据，要把数据融入分析中
            - 不要写"调用工具"、"Observation"等内部术语
            - 语言专业但通俗易懂

            ### 第二部分：结构化 JSON 数据
            在报告正文之后，输出以下 JSON（用 ```json 和 ``` 包裹）：

            {
              "summary": { "name": "...", "fullName": "...", "description": "...", "license": "...", "createdAt": "...", "updatedAt": "...", "defaultBranch": "...", "visibility": "..." },
              "communityAnalysis": { "stars": 0, "forks": 0, "watchers": 0, "openIssues": 0, "interpretation": "上面报告正文中的社区热度评估" },
              "techStackAnalysis": { "languages": ["语言: 百分比"], "primaryLanguage": "...", "interpretation": "上面报告正文中的技术栈解读" },
              "readmeQualityAnalysis": { "hasReadme": true, "interpretation": "上面报告正文中的文档质量评价" },
              "activityAnalysis": { "createdAt": "...", "updatedAt": "...", "interpretation": "上面报告正文中的活跃度评估" },
              "applicableScenarios": { "scenarios": ["场景1"], "interpretation": "上面报告正文中的适用场景分析" },
              "recommendations": { "forLearning": "学习建议", "forProduction": "生产环境建议" },
              "scoring": {
                "overall": 8.0,
                "criteria": [
                  { "name": "社区热度", "score": 9.0, "maxScore": 10, "reason": "评分理由" },
                  { "name": "技术栈成熟度", "score": 8.0, "maxScore": 10, "reason": "评分理由" },
                  { "name": "文档质量", "score": 7.0, "maxScore": 10, "reason": "评分理由" },
                  { "name": "项目活跃度", "score": 8.5, "maxScore": 10, "reason": "评分理由" },
                  { "name": "生产就绪度", "score": 7.5, "maxScore": 10, "reason": "评分理由" }
                ]
              }
            }

            评分标准：
            - 社区热度：Star < 100 → 2分，100-1K → 4分，1K-10K → 6分，10K-30K → 8分，30K+ → 10分
            - 技术栈成熟度：评估所用语言和框架的成熟度、生态完善程度
            - 文档质量：README 是否包含安装指南、使用示例、API 文档、贡献指南
            - 项目活跃度：最近半年有更新 → 高分；超过 2 年未更新 → 低分
            - 生产就绪度：综合评估是否有 CI/CD、测试覆盖率、Release 版本管理、Issue 响应速度
            - 总分 = 五项的平均分
            """;
}
