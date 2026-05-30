package com.example.repoagent.tool;

import com.example.repoagent.common.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * GitHub URL 解析工具测试。
 * 覆盖 6 种合法格式 + 多种非法输入。
 */
class GitHubRepoParseToolTest {

    private final GitHubRepoParseTool parser = new GitHubRepoParseTool();

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            https://github.com/spring-projects/spring-boot    | spring-projects | spring-boot
            github.com/spring-projects/spring-boot            | spring-projects | spring-boot
            https://github.com/spring-projects/spring-boot.git| spring-projects | spring-boot
            https://github.com/user/repo/blob/main/README.md  | user            | repo
            https://github.com/user/repo/issues/1234          | user            | repo
            https://github.com/owner/repo/                    | owner           | repo
            """)
    @DisplayName("应正确解析合法的 GitHub URL 格式")
    void shouldParseValidUrls(String url, String expectedOwner, String expectedRepo) {
        var result = parser.parse(url);

        assertThat(result.owner()).isEqualTo(expectedOwner);
        assertThat(result.repo()).isEqualTo(expectedRepo);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            https://gitlab.com/group/project
            https://github.com/owner
            not-a-url
            https://google.com
            """)
    @DisplayName("非 GitHub URL 或不完整 URL 应抛出 InvalidUrlException")
    void shouldThrowForInvalidUrls(String url) {
        assertThatThrownBy(() -> parser.parse(url))
                .isInstanceOf(BusinessException.InvalidUrlException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("空或 null 输入应抛出 InvalidUrlException")
    void shouldThrowForNullOrEmpty(String url) {
        assertThatThrownBy(() -> parser.parse(url))
                .isInstanceOf(BusinessException.InvalidUrlException.class);
    }

    @Test
    @DisplayName("ParsedUrl.toString() 应格式化为 owner/repo")
    void shouldFormatParsedUrl() {
        var result = parser.parse("https://github.com/owner/repo");
        assertThat(result.toString()).isEqualTo("owner/repo");
    }
}
