package com.interview.service;

import com.interview.vo.Auth;
import com.interview.dto.RegisterRequest;
import com.interview.vo.UserVo;

public interface UserService {

    String register(RegisterRequest req);

    Auth login(RegisterRequest req);

    /** 登出：删掉 Redis 白名单，当前 token 立即失效 */
    void logout();

    UserVo getbyId();
}
