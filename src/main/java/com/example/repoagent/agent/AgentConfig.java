package com.example.repoagent.agent;

import com.example.repoagent.tool.GitHubLanguageTool;
import com.example.repoagent.tool.GitHubReadmeTool;
import com.example.repoagent.tool.GitHubRepositoryTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Agent 配置类。
 * <p>
 * 将 @Tool 注解的工具方法组装为 ToolCallback 数组，注入 ReactAgent。
 * ChatModel 通过接口注入（非具体实现类），方便切换模型提供商。
 */
@Configuration
public class AgentConfig {

    private static final Logger log = LoggerFactory.getLogger(AgentConfig.class);

    /**
     * 从 @Tool 注解的 Bean 中创建 ToolCallback 数组。
     * ToolCallbacks.from() 会自动扫描对象上的 @Tool 方法。
     */
    @Bean
    public ToolCallback[] agentToolCallbacks(
            GitHubRepositoryTool repoInfoTool,
            GitHubLanguageTool languageTool,
            GitHubReadmeTool readmeTool
    ) {
        ToolCallback[] callbacks = ToolCallbacks.from(repoInfoTool, languageTool, readmeTool);
        log.info("已注册 {} 个 Agent 工具回调", callbacks.length);
        return callbacks;
    }

    /**
     * 诊断日志：打印当前使用的 ChatModel 实现类。
     */
    @Bean
    public Object agentModelInfo(ChatModel chatModel) {
        log.info("ChatModel 实现类: {}", chatModel.getClass().getName());
        return null;
    }
}
