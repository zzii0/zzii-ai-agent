package com.nylg.zziiaiagent.controller;

import com.nylg.zziiaiagent.common.BaseResponse;
import com.nylg.zziiaiagent.common.ResultUtils;
import com.nylg.zziiaiagent.dto.LoginRequest;
import com.nylg.zziiaiagent.dto.LoginResponse;
import com.nylg.zziiaiagent.dto.RegisterRequest;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.exception.ThrowUtils;
import com.nylg.zziiaiagent.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user")
@Slf4j
public class UserController {

    @Resource
    private UserService userService;

    @PostMapping("/register")
    public BaseResponse<LoginResponse> register(@RequestBody RegisterRequest request) {
        ThrowUtils.throwIfNull(request, ErrorCode.PARAMS_ERROR, "请求体不能为空");
        ThrowUtils.throwIfBlank(request.getUsername(), ErrorCode.PARAMS_ERROR, "用户名不能为空");
        ThrowUtils.throwIfBlank(request.getPassword(), ErrorCode.PARAMS_ERROR, "密码不能为空");

        if (request.getUsername().length() < 3 || request.getUsername().length() > 20) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户名长度必须在3-20个字符之间");
        }
        if (request.getPassword().length() < 6) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码长度不能少于6个字符");
        }

        LoginResponse response = userService.register(request);
        log.info("用户注册成功: {}", request.getUsername());
        return ResultUtils.success(response);
    }

    @PostMapping("/login")
    public BaseResponse<LoginResponse> login(@RequestBody LoginRequest request) {
        ThrowUtils.throwIfNull(request, ErrorCode.PARAMS_ERROR, "请求体不能为空");
        ThrowUtils.throwIfBlank(request.getUsername(), ErrorCode.PARAMS_ERROR, "用户名不能为空");
        ThrowUtils.throwIfBlank(request.getPassword(), ErrorCode.PARAMS_ERROR, "密码不能为空");

        LoginResponse response = userService.login(request);
        log.info("用户登录成功: {}", request.getUsername());
        return ResultUtils.success(response);
    }
}
