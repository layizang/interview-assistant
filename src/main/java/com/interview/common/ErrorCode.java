package com.interview.common;

/**
 * 业务错误码。与 docs/api.md 第 7 节一一对应，改这里必须同步改文档。
 */
public final class ErrorCode {

    private ErrorCode() {
    }

    public static final int OK = 200;
    public static final int PARAM_ERROR = 400;
    public static final int UNAUTHORIZED = 401;
    public static final int FORBIDDEN = 403;
    public static final int NOT_FOUND = 404;
    public static final int CONFLICT = 409;
    public static final int TOO_MANY_REQUESTS = 429;
    public static final int SERVER_ERROR = 500;
    public static final int AI_SERVICE_ERROR = 502;
}
