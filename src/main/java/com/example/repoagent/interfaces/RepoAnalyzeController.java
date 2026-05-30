package com.example.repoagent.interfaces;

import com.example.repoagent.application.RepoAnalyzeService;
import com.example.repoagent.common.ApiResponse;
import com.example.repoagent.dto.AnalyzeRequest;
import com.example.repoagent.dto.AnalyzeResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;

/**
 * 仓库分析 REST 控制器。
 * <p>
 * 主接口：POST /api/repos/analyze — SSE 流式分析。
 * Agent 的完整 ReAct 循环（思考 → 工具调用 → 观察结果 → 报告）
 * 通过 SSE 实时推送给客户端。
 */
@RestController
@RequestMapping("/api/repos")
public class RepoAnalyzeController {

    private static final Logger log = LoggerFactory.getLogger(RepoAnalyzeController.class);

    private final RepoAnalyzeService repoAnalyzeService;

    public RepoAnalyzeController(RepoAnalyzeService repoAnalyzeService) {
        this.repoAnalyzeService = repoAnalyzeService;
    }

    /**
     * SSE 流式分析 GitHub 仓库（主接口）。
     * <p>
     * 客户端会实时收到 Agent 的思考过程：
     * 推理步骤 → 工具调用 → 工具返回结果 → 最终 JSON 报告。
     *
     * @param request 包含 GitHub URL
     * @return SseEmitter 流式输出分析过程
     */
    @PostMapping(value = "/analyze", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter analyzeStream(@Valid @RequestBody AnalyzeRequest request) {
        log.info("收到 SSE 流式分析请求: {}", request.githubUrl());

        SseEmitter emitter = new SseEmitter(120_000L); // 2 分钟超时

        repoAnalyzeService.analyzeStream(request.githubUrl())
                .subscribe(
                        chunk -> {
                            try {
                                emitter.send(SseEmitter.event()
                                        .name("analysis_chunk")
                                        .data(chunk));
                            } catch (IOException e) {
                                log.warn("SSE 发送失败，关闭连接", e);
                                emitter.completeWithError(e);
                            }
                        },
                        error -> {
                            log.error("分析流出错", error);
                            try {
                                emitter.send(SseEmitter.event()
                                        .name("error")
                                        .data(Map.of("message", error.getMessage())));
                            } catch (IOException ignored) {
                                // emitter 已关闭
                            }
                            emitter.completeWithError(error);
                        },
                        () -> {
                            log.info("分析流完成");
                            try {
                                emitter.send(SseEmitter.event()
                                        .name("done")
                                        .data(Map.of("status", "已完成")));
                            } catch (IOException ignored) {
                                // emitter 已关闭
                            }
                            emitter.complete();
                        }
                );

        return emitter;
    }

    /**
     * 同步分析接口（降级备用）。
     * 一次性返回完整的 JSON 分析报告。
     */
    @PostMapping("/analyze-sync")
    public ResponseEntity<ApiResponse<AnalyzeResponse>> analyzeSync(@Valid @RequestBody AnalyzeRequest request) {
        log.info("收到同步分析请求: {}", request.githubUrl());
        AnalyzeResponse result = repoAnalyzeService.analyze(request.githubUrl());
        return ResponseEntity.ok(ApiResponse.ok(result, "分析完成"));
    }

    /**
     * 健康检查接口。
     */
    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, String>>> health() {
        return ResponseEntity.ok(ApiResponse.ok(
                Map.of("status", "UP"),
                "服务正常"
        ));
    }
}
