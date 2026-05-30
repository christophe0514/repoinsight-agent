package com.example.repoagent.dto;

import java.time.Instant;

/**
 * 仓库分析响应 DTO。
 * report 字段使用 Object 类型（实际为 Map&lt;String, Object&gt;），
 * 由 Agent 动态生成 7 个分析维度的内容。
 */
public record AnalyzeResponse(
        String owner,
        String repo,
        Instant analyzedAt,
        Object report   // Map<String, Object> — Agent 生成的 7 维度分析
) {}
