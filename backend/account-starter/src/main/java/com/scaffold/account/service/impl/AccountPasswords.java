package com.scaffold.account.service.impl;

import com.scaffold.account.entity.User;
import com.scaffold.account.mapper.UserMapper;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;

@RequiredArgsConstructor
public class AccountPasswords {
    private final UserMapper users;
    private final PasswordEncoder encoder;

    void validate(String password) {
        if (password == null || password.isBlank()) {
            throw new BizException(ResultCode.PARAM_INVALID, "新密码不能为空");
        }
        if (password.length() < 6 || password.length() > 32) {
            throw new BizException(ResultCode.PARAM_INVALID, "新密码长度需为 6-32 位");
        }
    }

    String encode(String password) {
        validate(password);
        return encoder.encode(password);
    }

    boolean matches(String password, String hash) {
        return encoder.matches(password, hash);
    }

    void replace(Long userId, String rawPassword) {
        User patch = new User();
        patch.setId(userId);
        patch.setPassword(encoder.encode(rawPassword));
        users.updateById(patch);
    }
}
