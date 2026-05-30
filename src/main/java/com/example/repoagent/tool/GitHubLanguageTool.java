package com.example.repoagent.tool;

import com.example.repoagent.infrastructure.github.GitHubApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Agent 工具：获取仓库编程语言分布。
 * 基于字节数计算每种语言的占比，按占比降序排列。
 */
@Component
public class GitHubLanguageTool {

    private static final Logger log = LoggerFactory.getLogger(GitHubLanguageTool.class);

    private final GitHubApiClient gitHubApiClient;

    public GitHubLanguageTool(GitHubApiClient gitHubApiClient) {
        this.gitHubApiClient = gitHubApiClient;
    }

    @Tool(description = """
            获取 GitHub 仓库的编程语言分布。
            返回每种语言及其基于代码字节数计算的百分比占比。
            用于了解仓库的技术栈构成。""")
    public String getLanguages(
            @ToolParam(description = "仓库所有者（用户名或组织名）") String owner,
            @ToolParam(description = "仓库名称") String repo) {

        log.info("工具调用: getLanguages(owner={}, repo={})", owner, repo);

        try {
            Map<String, Long> languageBytes = gitHubApiClient.fetchLanguages(owner, repo);

            if (languageBytes.isEmpty()) {
                return "该仓库没有语言数据。";
            }

            long totalBytes = languageBytes.values().stream().mapToLong(Long::longValue).sum();

            LinkedHashMap<String, Double> sorted = languageBytes.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .collect(Collectors.toMap(
                            Map.Entry::getKey,
                            e -> (e.getValue() * 100.0) / totalBytes,
                            (a, b) -> a,
                            LinkedHashMap::new
                    ));

            StringBuilder sb = new StringBuilder();
            sb.append("=== 编程语言分布 ===\n");
            sb.append("语言总数: ").append(sorted.size()).append("\n\n");

            int rank = 1;
            for (var entry : sorted.entrySet()) {
                sb.append(String.format("%d. %s - %.1f%%\n",
                        rank++, entry.getKey(), entry.getValue()));
            }

            return sb.toString();

        } catch (Exception e) {
            log.error("获取语言分布失败 {}/{}", owner, repo, e);
            return "[ERROR] 获取语言分布失败: " + e.getMessage();
        }
    }
}
