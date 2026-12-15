package com.scaffold.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.scaffold.account.dto.ProfileUpdateRequest;
import com.scaffold.account.entity.User;
import com.scaffold.account.enums.EnableStatus;
import com.scaffold.account.mapper.UserMapper;
import com.scaffold.account.service.RbacService;
import com.scaffold.account.service.UserService;
import com.scaffold.auth.model.LoginUser;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final UserMapper users;
    private final RbacService rbacService;
    private final AccountPasswords passwords;

    @Override
    public User getProfile(Long userId) {
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        return findProfile(userId);
    }

    @Override
    public User updateProfile(Long userId, ProfileUpdateRequest request) {
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        assertProfileFieldLength(request.nickname(), "昵称", 32);
        assertProfileFieldLength(request.email(), "邮箱", 64);
        assertProfileFieldLength(request.phone(), "手机号", 20);

        // 三个字段都为 null 时无字段可改：直接返回当前资料，
        // 否则会拼出没有 SET 子句的 UPDATE 语句，把一次无意义的请求变成 500
        if (request.nickname() == null && request.email() == null && request.phone() == null) {
            return findProfile(userId);
        }

        // 仅拼装可改字段，避免实体上其它 null 字段被 update 覆盖成空
        User patch = new User();
        patch.setId(userId);
        patch.setNickname(request.nickname());
        patch.setEmail(request.email());
        patch.setPhone(request.phone());
        users.updateById(patch);
        return findProfile(userId);
    }

    /** 本人资料字段长度校验：超长值落库会被截断，宁可在此拦下 */
    private void assertProfileFieldLength(String value, String field, int max) {
        if (value != null && value.length() > max) {
            throw new BizException(ResultCode.PARAM_INVALID, field + "长度不能超过 " + max + " 个字符");
        }
    }

    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = users.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "用户不存在");
        }
        if (oldPassword == null || !passwords.matches(oldPassword, user.getPassword())) {
            throw new BizException(ResultCode.PARAM_INVALID, "原密码错误");
        }
        passwords.validate(newPassword);
        if (passwords.matches(newPassword, user.getPassword())) {
            throw new BizException(ResultCode.PARAM_INVALID, "新密码不能与原密码相同");
        }
        passwords.replace(userId, newPassword);
    }

    private User findProfile(Long userId) {
        User user = users.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "用户不存在");
        }
        user.setPassword(null);
        return user;
    }

    @Override
    public LoginUser loadUserByUsername(String username) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, username);
        User user = users.selectOne(wrapper);
        if (user == null) {
            return null;
        }
        if (user.getStatus() == EnableStatus.DISABLED) {
            throw new BizException(ResultCode.FORBIDDEN, "用户已被禁用");
        }
        LoginUser loginUser = new LoginUser();
        loginUser.setId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setNickname(user.getNickname());
        loginUser.setEmail(user.getEmail());
        loginUser.setPhone(user.getPhone());
        loginUser.setStatus(user.getStatus() == null ? null : user.getStatus().getCode());
        loginUser.setCreateTime(user.getCreateTime());
        loginUser.setUpdateTime(user.getUpdateTime());
        loginUser.setPassword(user.getPassword());
        // 通过 RBAC 服务加载角色与权限编码，写入 LoginUser → token claims
        loginUser.setRoles(rbacService.listRoleCodesByUserId(user.getId()));
        loginUser.setPermissions(rbacService.listPermissionCodesByUserId(user.getId()));
        return loginUser;
    }
}
