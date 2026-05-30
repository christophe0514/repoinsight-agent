package com.example.repoagent.tool;

import com.example.repoagent.infrastructure.github.GitHubApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Agent 工具：获取仓库 README 内容。
 * README 超出配置上限时自动截断，避免超过 LLM 上下文窗口。
 */
@Component
public class GitHubReadmeTool {

    private static final Logger log = LoggerFactory.getLogger(GitHubReadmeTool.class);

    private final GitHubApiClient gitHubApiClient;

    public GitHubReadmeTool(GitHubApiClient gitHubApiClient) {
        this.gitHubApiClient = gitHubApiClient;
    }

    @Tool(description = """
            获取 GitHub 仓库的 README 内容（Markdown 格式）。
            用于分析文档质量、安装说明、示例代码等项目文档完整度。""")
    public String getReadme(
            @ToolParam(description = "仓库所有者（用户名或组织名）") String owner,
            @ToolParam(description = "仓库名称") String repo) {

        log.info("工具调用: getReadme(owner={}, repo={})", owner, repo);

        try {
            String readme = gitHubApiClient.fetchReadme(owner, repo);

            if (readme == null || readme.isBlank()) {
                return "该仓库没有 README 文件。";
            }

            return "## " + owner + "/" + repo + " 的 README\n\n" + readme;

        } catch (Exception e) {
            log.error("获取 README 失败 {}/{}", owner, repo, e);
            return "[ERROR] 获取 README 失败: " + e.getMessage();
        }
    }
}
