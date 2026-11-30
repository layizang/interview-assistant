package com.interview.controller;

import com.interview.auth.UserContext;
import com.interview.common.Result;
import com.interview.dto.UserLlmConfigSaveRequest;
import com.interview.service.UserLlmConfigService;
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
 * 用户自己的 LLM API 配置。key 只以密文落库，GET 只回显掩码。
 */
@RestController
@RequestMapping("/settings/llm")
@RequiredArgsConstructor
public class SettingsController {

    private final UserLlmConfigService userLlmConfigService;

    @GetMapping
    public Result<UserLlmConfigVo> get() {
        return Result.ok(userLlmConfigService.get(UserContext.require()));
    }

    @PutMapping
    public Result<UserLlmConfigVo> save(@RequestBody UserLlmConfigSaveRequest request) {
        return Result.ok(userLlmConfigService.save(UserContext.require(), request));
    }

    @DeleteMapping
    public Result<Void> clear() {
        userLlmConfigService.clear(UserContext.require());
        return Result.ok();
    }

    @PostMapping("/test")
    public Result<Void> test(@RequestBody(required = false) UserLlmConfigSaveRequest request) {
        userLlmConfigService.test(UserContext.require(), request);
        return Result.ok();
    }
}
