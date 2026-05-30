package com.example.repoagent.tool;

import com.example.repoagent.common.BusinessException;
import com.example.repoagent.infrastructure.github.GitHubApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Agent 工具：获取 GitHub 仓库基础信息。
 * 内部调用 GitHubApiClient，将结果格式化为 Agent 友好的文本。
 */
@Component
public class GitHubRepositoryTool {

    private static final Logger log = LoggerFactory.getLogger(GitHubRepositoryTool.class);

    private final GitHubApiClient gitHubApiClient;

    public GitHubRepositoryTool(GitHubApiClient gitHubApiClient) {
        this.gitHubApiClient = gitHubApiClient;
    }

    @Tool(description = """
            获取 GitHub 仓库的基础信息。
            返回：Star 数、Fork 数、Watcher 数、Open Issues 数、项目描述、开源协议、
            创建时间、最后更新时间、Topics 标签、默认分支、可见性。
            务必首先调用此工具以确认仓库是否存在。""")
    public String getRepoInfo(
            @ToolParam(description = "仓库所有者（用户名或组织名）") String owner,
            @ToolParam(description = "仓库名称") String repo) {

        log.info("工具调用: getRepoInfo(owner={}, repo={})", owner, repo);

        try {
            var info = gitHubApiClient.fetchRepoInfo(owner, repo);

            StringBuilder sb = new StringBuilder();
            sb.append("=== 仓库基础信息 ===\n");
            sb.append("完整名称: ").append(info.fullName()).append("\n");
            sb.append("项目描述: ").append(nullToEmpty(info.description())).append("\n");
            sb.append("Star 数: ").append(info.stars()).append("\n");
            sb.append("Fork 数: ").append(info.forks()).append("\n");
            sb.append("Watcher 数: ").append(info.watchers()).append("\n");
            sb.append("Open Issues: ").append(info.openIssues()).append("\n");
            sb.append("主要语言: ").append(nullToEmpty(info.language())).append("\n");

            if (info.license() != null) {
                sb.append("开源协议: ").append(info.license().spdxId())
                        .append("（").append(info.license().name()).append("）\n");
            } else {
                sb.append("开源协议: 未声明\n");
            }

            sb.append("可见性: ").append(info.visibility()).append("\n");
            sb.append("默认分支: ").append(info.defaultBranch()).append("\n");
            sb.append("创建时间: ").append(info.createdAt()).append("\n");
            sb.append("最后更新: ").append(info.updatedAt()).append("\n");

            if (info.topics() != null && !info.topics().isEmpty()) {
                sb.append("Topics: ").append(String.join(", ", info.topics())).append("\n");
            }

            return sb.toString();

        } catch (BusinessException.RepoNotFoundException e) {
            return "[ERROR] " + e.getMessage();
        } catch (Exception e) {
            log.error("获取仓库信息失败 {}/{}", owner, repo, e);
            return "[ERROR] 获取仓库信息失败: " + e.getMessage();
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "N/A" : s;
    }
}
