package com.interview.auth;

import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Objects;

/**
 * 鉴权拦截器：校验 token 合法，并且 jti 必须与 Redis 白名单一致。
 * 白名单的意义：登出、改密码、禁用账号后能立刻让旧 token 失效，不用等它自然过期。
 */
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    /** Redis key 前缀，value 是该用户当前有效的 jti */
    public static final String LOGIN_KEY_PREFIX = "login:";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redis;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 浏览器跨域预检不带 token，直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }

        Long uid;
        String jti;
        try {
            Claims claims = jwtUtil.parse(header.substring(BEARER_PREFIX.length()));
            uid = Long.valueOf(claims.getSubject());
            jti = claims.getId();
        } catch (JwtException | IllegalArgumentException e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }

        String cached = redis.opsForValue().get(LOGIN_KEY_PREFIX + uid);
        if (!Objects.equals(jti, cached)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录");
        }

        UserContext.set(uid);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }
}
