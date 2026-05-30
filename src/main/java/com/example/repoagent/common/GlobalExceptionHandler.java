package com.example.repoagent.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器，将业务异常映射为规范的 HTTP 响应。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // --- 400 Bad Request ---

    @ExceptionHandler(BusinessException.InvalidUrlException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidUrl(BusinessException.InvalidUrlException ex) {
        log.warn("无效的 URL: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(ApiResponse.fail(ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("参数校验失败");
        log.warn("参数校验失败: {}", detail);
        return ResponseEntity.badRequest().body(ApiResponse.fail(detail));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("参数错误: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(ApiResponse.fail(ex.getMessage()));
    }

    // --- 404 Not Found ---

    @ExceptionHandler(BusinessException.RepoNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleRepoNotFound(BusinessException.RepoNotFoundException ex) {
        log.warn("仓库不存在: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(ex.getMessage()));
    }

    // --- 429 Too Many Requests ---

    @ExceptionHandler(BusinessException.RateLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleRateLimit(BusinessException.RateLimitExceededException ex) {
        log.warn("GitHub API 限流");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(ApiResponse.fail(ex.getMessage()));
    }

    // --- 502 Bad Gateway ---

    @ExceptionHandler(BusinessException.GithubApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleGithubApiError(BusinessException.GithubApiException ex) {
        log.error("GitHub API 错误: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(ApiResponse.fail(ex.getMessage()));
    }

    // --- 504 Gateway Timeout ---

    @ExceptionHandler(BusinessException.AnalysisTimeoutException.class)
    public ResponseEntity<ApiResponse<Void>> handleTimeout(BusinessException.AnalysisTimeoutException ex) {
        log.error("分析超时: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(ApiResponse.fail(ex.getMessage()));
    }

    // --- 500 Internal Server Error ---

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnknown(Exception ex) {
        log.error("未知错误", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail("服务器内部错误，请稍后重试。"));
    }
}
