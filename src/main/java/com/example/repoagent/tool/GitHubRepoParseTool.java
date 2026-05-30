package com.example.repoagent.tool;

import com.example.repoagent.common.BusinessException;
import com.example.repoagent.dto.ParsedUrl;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub URL 解析工具。
 * 这是确定性工具（纯正则匹配），由 ApplicationService 在 Agent 循环之前直接调用，
 * 不作为 Agent Tool 注册，以节省 Token 和响应时间。
 */
@Component
public class GitHubRepoParseTool {

    private static final Pattern GITHUB_URL_PATTERN = Pattern.compile(
            "^(?:https?://)?(?:www\\.)?github\\.com/([^/]+)/([^/?#.]+)" +
                    "(?:\\.git)?(?:/.*)?$",
            Pattern.CASE_INSENSITIVE
    );

    /**
     * 解析 GitHub URL，提取 owner 和仓库名。
     *
     * @param githubUrl GitHub 仓库 URL
     * @return 包含 owner 和 repo 的 ParsedUrl
     * @throws BusinessException.InvalidUrlException 如果 URL 格式不合法
     */
    public ParsedUrl parse(String githubUrl) {
        if (githubUrl == null || githubUrl.isBlank()) {
            throw new BusinessException.InvalidUrlException("(空)");
        }

        String trimmed = githubUrl.trim();

        // 去除末尾斜杠
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }

        Matcher matcher = GITHUB_URL_PATTERN.matcher(trimmed);

        if (!matcher.matches()) {
            throw new BusinessException.InvalidUrlException(trimmed);
        }

        String owner = matcher.group(1);
        String repo = matcher.group(2);

        if (owner == null || owner.isBlank() || repo == null || repo.isBlank()) {
            throw new BusinessException.InvalidUrlException(trimmed);
        }

        return new ParsedUrl(owner, repo);
    }
}
