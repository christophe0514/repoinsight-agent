package com.example.repoagent.application;

import com.example.repoagent.agent.GitHubRepoAgent;
import com.example.repoagent.common.BusinessException;
import com.example.repoagent.dto.AnalyzeResponse;
import com.example.repoagent.dto.ParsedUrl;
import com.example.repoagent.tool.GitHubRepoParseTool;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.*;

/**
 * 应用服务层——编排分析流程：
 * 1. 解析 GitHub URL（确定性逻辑，Agent 之前完成）
 * 2. 委托 Agent 收集数据并生成报告
 * 3. 解析 Agent 输出的 JSON
 * <p>
 * 架构：Controller → Service → Agent → Tool → GitHub API
 */
@Service
public class RepoAnalyzeService {

    private static final Logger log = LoggerFactory.getLogger(RepoAnalyzeService.class);

    private final GitHubRepoParseTool urlParser;
    private final GitHubRepoAgent agent;
    private final ObjectMapper objectMapper;
    private final int timeoutSeconds;

    public RepoAnalyzeService(
            GitHubRepoParseTool urlParser,
            GitHubRepoAgent agent,
            ObjectMapper objectMapper,
            @Value("${agent.timeout-seconds:60}") int timeoutSeconds
    ) {
        this.urlParser = urlParser;
        this.agent = agent;
        this.objectMapper = objectMapper;
        this.timeoutSeconds = timeoutSeconds;
    }

    /**
     * 同步分析仓库，返回结构化报告。
     *
     * @param githubUrl GitHub 仓库 URL
     * @return 包含 7 维度分析的结构化报告
     */
    public AnalyzeResponse analyze(String githubUrl) {
        ParsedUrl parsed = urlParser.parse(githubUrl);
        log.info("URL 解析结果: {}/{}", parsed.owner(), parsed.repo());

        String rawReport = executeWithTimeout(parsed);
        Object report = parseReport(rawReport);
        log.info("{}/{} 分析完成", parsed.owner(), parsed.repo());

        return new AnalyzeResponse(parsed.owner(), parsed.repo(), Instant.now(), report);
    }

    /**
     * SSE 流式分析仓库。
     * 返回 Agent 完整 ReAct 循环的实时文本流。
     *
     * @param githubUrl GitHub 仓库 URL
     * @return Flux 文本流：推理过程、工具调用、观察结果、最终 JSON 报告
     */
    public Flux<String> analyzeStream(String githubUrl) {
        ParsedUrl parsed;
        try {
            parsed = urlParser.parse(githubUrl);
        } catch (Exception e) {
            return Flux.error(e);
        }

        log.info("开始流式分析 {}/{}", parsed.owner(), parsed.repo());

        return agent.stream(parsed.owner(), parsed.repo())
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .onErrorMap(e -> {
                    if (e instanceof TimeoutException) {
                        return new BusinessException.AnalysisTimeoutException(timeoutSeconds);
                    }
                    return e;
                })
                .doOnComplete(() -> log.info("{}/{} 流式分析完成", parsed.owner(), parsed.repo()))
                .doOnError(e -> log.error("{}/{} 流式分析失败", parsed.owner(), parsed.repo(), e));
    }

    private String executeWithTimeout(ParsedUrl parsed) {
        var executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> future = executor.submit(
                    () -> agent.analyze(parsed.owner(), parsed.repo()));
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new BusinessException.AnalysisTimeoutException(timeoutSeconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("分析被中断", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof BusinessException be) throw be;
            throw new RuntimeException("分析失败: " + cause.getMessage(), cause);
        } finally {
            executor.shutdownNow();
        }
    }

    @SuppressWarnings("unchecked")
    private Object parseReport(String rawReport) {
        String json = extractJson(rawReport);
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (JsonProcessingException e) {
            log.warn("无法将 Agent 输出解析为 JSON，返回原始文本");
            return Map.of("format", "raw", "rawContent", rawReport);
        }
    }

    private String extractJson(String text) {
        if (text == null || text.isBlank()) return "{}";
        String trimmed = text.trim();

        if (trimmed.startsWith("```json")) {
            int start = trimmed.indexOf("\n") + 1;
            int end = trimmed.lastIndexOf("```");
            if (end > start) return trimmed.substring(start, end).trim();
        }
        if (trimmed.startsWith("```") && trimmed.endsWith("```")) {
            int start = trimmed.indexOf("\n") + 1;
            int end = trimmed.lastIndexOf("```");
            if (end > start) return trimmed.substring(start, end).trim();
        }
        return trimmed;
    }
}
