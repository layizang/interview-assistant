package com.interview.dto;

import lombok.Data;

/**
 * 注册请求体。
 * 不直接用 User 接收：User 里有 status / deleted / passwordHash，
 * 直接暴露给前端等于允许对方伪造已禁用或已删除的账号。
 */
@Data
public class RegisterRequest {

    private String username;

    /** 明文密码，只在 Service 里 encode 一次，不落库、不打日志 */
    private String password;

    private String nickname;
}
