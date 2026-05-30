package com.example.repoagent.common;

/**
 * 应用统一业务异常基类。
 * 子类在 GlobalExceptionHandler 中映射到对应的 HTTP 状态码。
 */
public class BusinessException extends RuntimeException {

    private final String errorCode;

    public BusinessException(String message) {
        super(message);
        this.errorCode = "BUSINESS_ERROR";
    }

    public BusinessException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BusinessException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }

    // --- 具体异常子类 ---

    /**
     * GitHub URL 无法解析时抛出 → HTTP 400
     */
    public static class InvalidUrlException extends BusinessException {
        public InvalidUrlException(String url) {
            super("INVALID_URL", "无效的 GitHub URL：" + url
                    + "。支持的格式：https://github.com/owner/repo、github.com/owner/repo");
        }
    }

    /**
     * 仓库不存在时抛出 → HTTP 404
     */
    public static class RepoNotFoundException extends BusinessException {
        public RepoNotFoundException(String owner, String repo) {
            super("REPO_NOT_FOUND", "仓库不存在：" + owner + "/" + repo);
        }
    }

    /**
     * GitHub API 限流时抛出 → HTTP 429
     */
    public static class RateLimitExceededException extends BusinessException {
        public RateLimitExceededException() {
            super("RATE_LIMIT_EXCEEDED",
                    "GitHub API 调用次数已达上限。请配置 Personal Access Token 或稍后重试。");
        }
    }

    /**
     * GitHub API 不可达时抛出 → HTTP 502
     */
    public static class GithubApiException extends BusinessException {
        public GithubApiException(String detail) {
            super("GITHUB_API_ERROR", "无法访问 GitHub API：" + detail);
        }
    }

    /**
     * 分析超时时抛出 → HTTP 504
     */
    public static class AnalysisTimeoutException extends BusinessException {
        public AnalysisTimeoutException(int timeoutSeconds) {
            super("ANALYSIS_TIMEOUT", "分析超时（" + timeoutSeconds + " 秒），请稍后重试。");
        }
    }
}
