package com.example.repoagent.tool;

import com.example.repoagent.common.BusinessException;
import com.example.repoagent.infrastructure.github.GitHubApiClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 仓库信息工具测试。
 */
@ExtendWith(MockitoExtension.class)
class GitHubRepositoryToolTest {

    @Mock
    private GitHubApiClient gitHubApiClient;

    @InjectMocks
    private GitHubRepositoryTool tool;

    @Test
    @DisplayName("成功时应返回格式化的仓库信息文本")
    void shouldReturnFormattedRepoInfo() {
        var repoInfo = new GitHubApiClient.RepoInfo(
                "spring-projects/spring-boot",
                "Spring Boot 帮助你创建独立的、生产级的应用",
                35000, 12000, 800, 500,
                "Java",
                new GitHubApiClient.LicenseInfo("apache-2.0", "Apache License 2.0", "Apache-2.0"),
                "public",
                Instant.parse("2013-03-01T00:00:00Z"),
                Instant.parse("2025-12-01T00:00:00Z"),
                List.of("spring", "java", "framework"),
                "main"
        );

        when(gitHubApiClient.fetchRepoInfo("spring-projects", "spring-boot")).thenReturn(repoInfo);

        String result = tool.getRepoInfo("spring-projects", "spring-boot");

        assertThat(result).contains("spring-projects/spring-boot");
        assertThat(result).contains("Star 数: 35000");
        assertThat(result).contains("Fork 数: 12000");
        assertThat(result).contains("Apache-2.0");
        assertThat(result).contains("Java");
    }

    @Test
    @DisplayName("仓库不存在时应返回 [ERROR] 前缀信息")
    void shouldReturnErrorWhenRepoNotFound() {
        when(gitHubApiClient.fetchRepoInfo("notfound", "repo"))
                .thenThrow(new BusinessException.RepoNotFoundException("notfound", "repo"));

        String result = tool.getRepoInfo("notfound", "repo");

        assertThat(result).startsWith("[ERROR]");
    }

    @Test
    @DisplayName("无 License 时应显示 '未声明'")
    void shouldHandleNullLicense() {
        var repoInfo = new GitHubApiClient.RepoInfo(
                "user/simple-repo",
                "一个简单项目",
                10, 2, 5, 0,
                null, null, "public",
                Instant.parse("2024-01-01T00:00:00Z"),
                Instant.parse("2024-06-01T00:00:00Z"),
                List.of(), "main"
        );

        when(gitHubApiClient.fetchRepoInfo("user", "simple-repo")).thenReturn(repoInfo);

        String result = tool.getRepoInfo("user", "simple-repo");

        assertThat(result).contains("开源协议: 未声明");
        assertThat(result).contains("Star 数: 10");
    }
}
