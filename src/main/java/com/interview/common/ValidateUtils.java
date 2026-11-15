package com.interview.common;

import java.util.regex.Pattern;

/**
 * 入参格式校验。规则与 docs/api.md 1.1 一致，改这里必须同步改文档。
 * 校验失败一律抛 BizException(PARAM_ERROR, ...)，由 GlobalExceptionHandler 转成统一返回体。
 */
public final class ValidateUtils {

    /** 4~32 位，字母、数字、下划线 */
    private static final Pattern USERNAME = Pattern.compile("^[a-zA-Z0-9_]{4,32}$");

    /** 8~32 位，且至少包含一个字母和一个数字 */
    private static final Pattern PASSWORD = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,32}$");

    private ValidateUtils() {
    }

    public static void validateUsername(String username) {
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "用户名需为 4~32 位字母、数字或下划线");
        }
    }

    public static void validatePassword(String password) {
        if (password == null || !PASSWORD.matcher(password).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "密码需为 8~32 位，且至少包含字母和数字");
        }
    }

    /** 昵称可空；非空时最长 32 位（对应 user.nickname VARCHAR(32)） */
    public static void validateNickname(String nickname) {
        if (nickname != null && nickname.length() > 32) {
            throw new BizException(ErrorCode.PARAM_ERROR, "昵称不能超过 32 个字符");
        }
    }
}
