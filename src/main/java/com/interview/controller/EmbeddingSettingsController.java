package com.interview.controller;

import com.interview.auth.UserContext;
import com.interview.common.Result;
import com.interview.dto.UserLlmConfigSaveRequest;
import com.interview.service.UserEmbeddingConfigService;
import com.interview.vo.UserLlmConfigVo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户自己的 embedding 配置（可选）。key 只以密文落库，GET 只回显掩码。
 * 未配置时画像匹配退回 trait + bigram。
 */
@RestController
@RequestMapping("/settings/embedding")
@RequiredArgsConstructor
public class EmbeddingSettingsController {

    private final UserEmbeddingConfigService userEmbeddingConfigService;

    @GetMapping
    public Result<UserLlmConfigVo> get() {
        return Result.ok(userEmbeddingConfigService.get(UserContext.require()));
    }

    @PutMapping
    public Result<UserLlmConfigVo> save(@RequestBody UserLlmConfigSaveRequest request) {
        return Result.ok(userEmbeddingConfigService.save(UserContext.require(), request));
    }

    @DeleteMapping
    public Result<Void> clear() {
        userEmbeddingConfigService.clear(UserContext.require());
        return Result.ok();
    }

    @PostMapping("/test")
    public Result<Void> test(@RequestBody(required = false) UserLlmConfigSaveRequest request) {
        userEmbeddingConfigService.test(UserContext.require(), request);
        return Result.ok();
    }
}
