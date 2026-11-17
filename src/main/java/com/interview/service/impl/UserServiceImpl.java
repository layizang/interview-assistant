package com.interview.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.interview.auth.JwtInterceptor;
import com.interview.auth.JwtUtil;
import com.interview.auth.UserContext;
import com.interview.common.BizException;
import com.interview.common.ErrorCode;
import com.interview.common.ValidateUtils;
import com.interview.dto.RegisterRequest;
import com.interview.entity.User;
import com.interview.mapper.UserMapper;
import com.interview.service.UserService;
import com.interview.vo.Auth;
import com.interview.vo.UserVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final BCryptPasswordEncoder encoder;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redis;

    @Override
    public String register(RegisterRequest req) {
        ValidateUtils.validateUsername(req.getUsername());
        ValidateUtils.validatePassword(req.getPassword());
        ValidateUtils.validateNickname(req.getNickname());

        User one = getOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, req.getUsername()));
        if (one != null) {
            log.warn("注册失败 username={} 原因=用户名已存在", req.getUsername());
            throw new BizException(ErrorCode.CONFLICT, "该用户名已存在");
        }
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPasswordHash(encoder.encode(req.getPassword()));
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank()
                ? req.getUsername() : req.getNickname());
        user.setStatus(1);
        user.setDeleted(0);
        save(user);                      // 插入后 user.getId() 被回填
        log.info("用户注册成功 uid={} username={}", user.getId(), user.getUsername());
        return String.valueOf(user.getId());
    }

    @Override
    public Auth login(RegisterRequest req) {
        User one = getOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, req.getUsername()));

        // 用户不存在 / 已逻辑删除 / 密码错误：统一 401，不区分
        if (one == null || !encoder.matches(req.getPassword(), one.getPasswordHash())) {
            // 对外统一提示，但日志里要能看出是哪种——排错和防爆破分析都靠它
            log.warn("登录失败 username={} 原因={}", req.getUsername(),
                    one == null ? "用户不存在或已注销" : "密码错误");
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        // 密码正确后才看状态，避免未认证就能探测谁被禁用
        if (one.getStatus() == null || one.getStatus() != 1) {
            log.warn("登录失败 uid={} username={} 原因=账号已禁用", one.getId(), one.getUsername());
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }

        String jti = UUID.randomUUID().toString().replace("-", "");
        String token = jwtUtil.generate(one.getId(), jti);
        // 白名单：一个用户同时只有一张有效 token，TTL 与 token 有效期一致
        redis.opsForValue().set(JwtInterceptor.LOGIN_KEY_PREFIX + one.getId(), jti,
                jwtUtil.getExpireDays(), TimeUnit.DAYS);

        log.info("用户登录成功 uid={} username={}", one.getId(), one.getUsername());
        return new Auth(token, LocalDateTime.now().plusDays(jwtUtil.getExpireDays()));
    }

    @Override
    public void logout() {
        Long uid = UserContext.require();
        redis.delete(JwtInterceptor.LOGIN_KEY_PREFIX + uid);
        log.info("用户登出 uid={}", uid);
    }

    @Override
    public UserVo getbyId() {
        Long id = UserContext.get();
        User user = getById(id);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED,"用户不存在");
        }
        UserVo userVo = new UserVo();
        BeanUtil.copyProperties(user,userVo);

        return userVo;
    }
}
