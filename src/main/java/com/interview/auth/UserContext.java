package com.interview.auth;

import com.interview.common.BizException;
import com.interview.common.ErrorCode;

/**
 * 当前登录用户。由 JwtInterceptor 写入，Controller/Service 直接读。
 * 用完必须 clear，否则线程池复用线程时会串号。
 */
public final class UserContext {

    private static final ThreadLocal<Long> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long uid) {
        HOLDER.set(uid);
    }

    public static Long get() {
        return HOLDER.get();
    }

    public static Long require() {
        Long uid = HOLDER.get();
        if (uid == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return uid;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
