package com.nylg.zziiaiagent.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.nylg.zziiaiagent.dto.LoginRequest;
import com.nylg.zziiaiagent.dto.LoginResponse;
import com.nylg.zziiaiagent.dto.RegisterRequest;
import com.nylg.zziiaiagent.entity.User;

public interface UserService extends IService<User> {

    /**
     * 用户注册
     */
    LoginResponse register(RegisterRequest request);

    /**
     * 用户登录
     */
    LoginResponse login(LoginRequest request);
}