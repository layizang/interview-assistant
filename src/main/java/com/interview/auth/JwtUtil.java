package com.interview.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * JWT 签发与校验。
 * 约定：payload 里只放 uid（不可变、够用），不放用户名/角色——
 * 用户信息会变，而 token 一旦签发就改不了。
 */
@Component
public class JwtUtil {

    private final SecretKey key;
    private final int expireDays;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.expire-days}") int expireDays) {
        // HS256 要求密钥至少 32 字节，短了 Keys 会直接抛异常
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireDays = expireDays;
    }

    public String generate(Long uid) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(uid))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofDays(expireDays))))
                .signWith(key)
                .compact();
    }

    /**
     * 解析 uid。签名不对 / 已过期 / 格式非法都会抛 JwtException。
     */
    public Long parseUid(String token) throws JwtException {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return Long.valueOf(claims.getSubject());
    }

    public Instant expireAt() {
        return Instant.now().plus(Duration.ofDays(expireDays));
    }

    public int getExpireDays() {
        return expireDays;
    }
}
