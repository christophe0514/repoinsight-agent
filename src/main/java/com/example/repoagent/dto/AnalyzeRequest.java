package com.example.repoagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 仓库分析请求 DTO。
 */
public record AnalyzeRequest(
        @NotBlank(message = "githubUrl 不能为空")
        String githubUrl
) {}
