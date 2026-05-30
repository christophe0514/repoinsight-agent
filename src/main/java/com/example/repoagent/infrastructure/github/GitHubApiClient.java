package com.example.repoagent.infrastructure.github;

import com.example.repoagent.common.BusinessException;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/**
 * GitHub REST API 轻量客户端。
 * 基于 Spring 6 RestClient，仅封装仓库分析所需的 3 个 API 端点。
 */
@Component
public class GitHubApiClient {

    private static final Logger log = LoggerFactory.getLogger(GitHubApiClient.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final int readmeMaxChars;

    public GitHubApiClient(
            @Value("${github.api.base-url}") String baseUrl,
            @Value("${github.api.token:}") String token,
            @Value("${agent.readme-max-chars:8000}") int readmeMaxChars,
            ObjectMapper objectMapper
    ) {
        this.readmeMaxChars = readmeMaxChars;
        this.objectMapper = objectMapper;

        var builder = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader("User-Agent", "repoinsight-agent/0.1.0");

        if (token != null && !token.isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + token);
        }

        this.restClient = builder.build();
        log.info("GitHub API 客户端初始化完成。Base URL: {}, Token 配置: {}", baseUrl, !token.isBlank());
    }

    /**
     * 获取仓库基础信息。
     * GET /repos/{owner}/{repo}
     */
    public RepoInfo fetchRepoInfo(String owner, String repo) {
        log.info("正在获取仓库信息 {}/{}", owner, repo);

        var response = restClient.get()
                .uri("/repos/{owner}/{repo}", owner, repo)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((req, res) -> {
                    handleErrorStatus(res.getStatusCode(), owner, repo);
                    return objectMapper.readValue(res.getBody(), RepoInfo.class);
                });

        log.info("仓库信息获取成功: stars={}, forks={}", response.stars(), response.forks());
        return response;
    }

    /**
     * 获取编程语言分布。
     * GET /repos/{owner}/{repo}/languages
     */
    @SuppressWarnings("unchecked")
    public Map<String, Long> fetchLanguages(String owner, String repo) {
        log.info("正在获取语言分布 {}/{}", owner, repo);

        var response = restClient.get()
                .uri("/repos/{owner}/{repo}/languages", owner, repo)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((req, res) -> {
                    handleErrorStatus(res.getStatusCode(), owner, repo);
                    return (Map<String, Long>) objectMapper.readValue(res.getBody(), Map.class);
                });

        log.info("语言分布获取成功: {} 种语言", response.size());
        return response;
    }

    /**
     * 获取 README 内容（Base64 解码后返回）。
     * GET /repos/{owner}/{repo}/readme
     *
     * @return 解码后的 README 文本，无 README 时返回 null
     */
    public String fetchReadme(String owner, String repo) {
        log.info("正在获取 README {}/{}", owner, repo);

        JsonNode readmeNode = restClient.get()
                .uri("/repos/{owner}/{repo}/readme", owner, repo)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((req, res) -> {
                    if (res.getStatusCode().value() == 404) {
                        return null;
                    }
                    handleErrorStatus(res.getStatusCode(), owner, repo);
                    return objectMapper.readValue(res.getBody(), JsonNode.class);
                });

        if (readmeNode == null) {
            log.info("{}/{} 没有 README 文件", owner, repo);
            return null;
        }

        String content = readmeNode.get("content").asText();
        byte[] decoded = Base64.getMimeDecoder().decode(content.replaceAll("\\s", ""));
        String readme = new String(decoded);

        if (readme.length() > readmeMaxChars) {
            log.info("README 已截断: {} -> {} 字符", readme.length(), readmeMaxChars);
            readme = readme.substring(0, readmeMaxChars)
                    + "\n\n[README 内容已截断，原始长度: " + readme.length() + " 字符]";
        }

        return readme;
    }

    /**
     * 检查 HTTP 状态码，异常时抛出对应的业务异常。
     */
    private void handleErrorStatus(HttpStatusCode status, String owner, String repo) {
        if (status.is2xxSuccessful()) return;

        int code = status.value();
        switch (code) {
            case 404 -> throw new BusinessException.RepoNotFoundException(owner, repo);
            case 403 -> throw new BusinessException.RateLimitExceededException();
            default -> throw new BusinessException.GithubApiException(
                    "HTTP " + code + "，仓库 " + owner + "/" + repo);
        }
    }

    /**
     * GitHub 仓库基础信息 DTO。
     */
    public record RepoInfo(
            @JsonProperty("full_name") String fullName,
            String description,
            @JsonProperty("stargazers_count") int stars,
            @JsonProperty("forks_count") int forks,
            @JsonProperty("watchers_count") int watchers,
            @JsonProperty("open_issues_count") int openIssues,
            String language,
            LicenseInfo license,
            String visibility,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt,
            @JsonProperty("topics") java.util.List<String> topics,
            @JsonProperty("default_branch") String defaultBranch
    ) {}

    public record LicenseInfo(
            String key,
            String name,
            @JsonProperty("spdx_id") String spdxId
    ) {}
}
