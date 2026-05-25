package com.example.autodd.api;

import com.example.autodd.common.ApiResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 文档读取 API：提供 plan 目录下 markdown 文件的读取，供前端文档展示页面使用。
 */
@Slf4j
@RestController
@RequestMapping("/api/doc")
public class DocAPI {

    /**
     * 读取 plan 目录下的 markdown 文件内容。
     *
     * @param filename 文件名（必须带 .md 后缀，不含路径分隔符）
     * @return 文件纯文本内容
     */
    @GetMapping("/{filename}")
    public ApiResult<String> readDoc(@PathVariable String filename) {
        // 安全校验：只允许 .md 文件，禁止路径穿越
        if (filename == null || !filename.endsWith(".md") || filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            return ApiResult.error(com.example.autodd.common.ResultCode.PARAM_ERROR, "非法文件名");
        }

        Path path = Paths.get("plan", filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            return ApiResult.error(com.example.autodd.common.ResultCode.PARAM_ERROR, "文档不存在");
        }

        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            return ApiResult.success(content);
        } catch (IOException e) {
            log.error("[DocAPI] 读取文档失败, filename={}", filename, e);
            return ApiResult.error(com.example.autodd.common.ResultCode.SYSTEM_ERROR, "读取文档失败");
        }
    }
}
