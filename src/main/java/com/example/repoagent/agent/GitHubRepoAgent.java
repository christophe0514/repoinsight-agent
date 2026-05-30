package com.example.repoagent.agent;

import reactor.core.publisher.Flux;

/**
 * GitHub 仓库分析 Agent 接口。
 */
public interface GitHubRepoAgent {

    /**
     * 同步分析 GitHub 仓库。
     *
     * @param owner 仓库所有者（用户名或组织名）
     * @param repo  仓库名称
     * @return JSON 格式的分析报告
     */
    String analyze(String owner, String repo);

    /**
     * 流式分析 GitHub 仓库。
     * 返回一个 Flux，实时输出 Agent 的推理过程、工具调用和最终报告。
     *
     * @param owner 仓库所有者
     * @param repo  仓库名称
     * @return Agent ReAct 循环的文本流
     */
    Flux<String> stream(String owner, String repo);
}
