package com.example.repoagent.dto;

/**
 * GitHub 仓库 URL 解析结果。
 */
public record ParsedUrl(String owner, String repo) {

    @Override
    public String toString() {
        return owner + "/" + repo;
    }
}
