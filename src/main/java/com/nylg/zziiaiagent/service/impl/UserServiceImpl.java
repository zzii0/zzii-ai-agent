package com.nylg.zziiaiagent.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.nylg.zziiaiagent.dto.LoginRequest;
import com.nylg.zziiaiagent.dto.LoginResponse;
import com.nylg.zziiaiagent.dto.RegisterRequest;
import com.nylg.zziiaiagent.entity.User;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.mapper.UserMapper;
import com.nylg.zziiaiagent.service.UserService;
import com.nylg.zziiaiagent.util.JwtUtil;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 用户服务实现类
 * 提供用户注册、登录等业务功能，继承 MyBatis-Plus 的 ServiceImpl 以获得通用 CRUD 能力。
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User>
        implements UserService {

    /**
     * JWT 工具类，用于生成和解析访问令牌
     */
    @Resource
    private JwtUtil jwtUtil;

    /**
     * BCrypt 密码编码器，用于对用户密码进行加密和匹配验证
     */
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * 用户注册
     *
     * @param request 注册请求对象，包含用户名、密码、邮箱等信息
     * @return LoginResponse 登录响应对象，包含生成的 JWT 令牌、用户名和用户 ID
     * @throws BusinessException 如果用户名已存在，抛出业务异常（错误码 PARAMS_ERROR）
     */
    @Override
    public LoginResponse register(RegisterRequest request) {
        // 检查用户名是否已被占用
        if (this.lambdaQuery()
                .eq(User::getUsername, request.getUsername())
                .count() > 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户名已存在");
        }

        // 构建新用户实体
        User user = new User();
        user.setUsername(request.getUsername());
        // 对明文密码进行 BCrypt 加密后存储
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(request.getEmail());
        // 设置创建时间和更新时间
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        // 调用父类 ServiceImpl 的 save 方法保存用户到数据库
        this.save(user);

        // 为新用户生成 JWT 令牌（包含用户 ID 和用户名）
        String token = jwtUtil.generateToken(user.getId(), user.getUsername());

        // 构造并返回登录响应
        return LoginResponse.builder()
                .token(token)
                .username(user.getUsername())
                .userId(user.getId())
                .build();
    }

    /**
     * 用户登录
     *
     * @param request 登录请求对象，包含用户名和密码
     * @return LoginResponse 登录响应对象，包含生成的 JWT 令牌、用户名和用户 ID
     * @throws BusinessException 如果用户不存在或密码不匹配，抛出业务异常（错误码 PARAMS_ERROR）
     */
    @Override
    public LoginResponse login(LoginRequest request) {
        // 根据用户名查询用户信息
        User user = this.lambdaQuery()
                .eq(User::getUsername, request.getUsername())
                .one();

        // 用户不存在，抛出异常（统一提示用户名或密码错误，避免信息泄露）
        if (user == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户名或密码错误");
        }

        // 验证密码是否匹配（BCrypt 自动处理盐值比对）
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户名或密码错误");
        }

        // 生成 JWT 令牌
        String token = jwtUtil.generateToken(user.getId(), user.getUsername());

        // 返回登录响应
        return LoginResponse.builder()
                .token(token)
                .username(user.getUsername())
                .userId(user.getId())
                .build();
    }
}