package com.interview.controller;

import com.interview.vo.Auth;
import com.interview.common.Result;
import com.interview.dto.RegisterRequest;
import com.interview.service.UserService;
import com.interview.vo.UserVo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
public class UserController {

    @Autowired
    private UserService userService;

    @PostMapping("/auth/register")
    public Result<String> registerUser(@RequestBody RegisterRequest req) {
        return Result.ok(userService.register(req));
    }
    @PostMapping("/auth/login")
    public Result<Auth> login(@RequestBody RegisterRequest req) {
        return Result.ok(userService.login(req));
    }

    @PostMapping("/auth/logout")
    public Result<Void> logout() {
        userService.logout();
        return Result.ok();
    }
    @GetMapping("/users/me")
    public Result<UserVo> getUserById() {
        return Result.ok(userService.getbyId());
    }

}
