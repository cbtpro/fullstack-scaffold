package com.scaffold.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.scaffold.account.entity.User;
import com.scaffold.account.entity.UserRole;
import com.scaffold.account.enums.EnableStatus;
import com.scaffold.account.mapper.UserMapper;
import com.scaffold.account.mapper.UserRoleMapper;
import com.scaffold.account.service.UserAdminService;
import com.scaffold.common.api.PageQuery;
import com.scaffold.common.api.PageResult;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RequiredArgsConstructor
public class UserAdminServiceImpl extends ServiceImpl<UserMapper, User> implements UserAdminService {
    private final UserRoleMapper userRoleMapper;
    private final AssociationIds associationIds;
    private final AccountPasswords passwords;

    @Override
    public PageResult<User> page(PageQuery query, String keyword) {
        Page<User> page = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            // 括号包裹 OR，避免后续追加 AND 条件时被 OR 吞掉
            wrapper.and(w -> w.like(User::getUsername, keyword)
                    .or().like(User::getNickname, keyword));
        }
        // 普通列表排序：创建时间倒序 + 主键倒序，保证稳定且确定
        wrapper.orderByDesc(User::getCreateTime).orderByDesc(User::getId);
        IPage<User> result = baseMapper.selectPage(page, wrapper);
        clearPassword(result.getRecords());
        return new PageResult<>(result.getTotal(), result.getCurrent(), result.getSize(), result.getRecords());
    }

    @Override
    public User getById(Long id) {
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "用户不存在");
        }
        user.setPassword(null);
        return user;
    }

    @Override
    public User create(User user) {
        if (user.getUsername() == null || user.getUsername().isBlank()) {
            throw new BizException(ResultCode.PARAM_INVALID, "用户名不能为空");
        }
        if (existsUsername(user.getUsername(), null)) {
            throw new BizException(ResultCode.PARAM_INVALID, "用户名已存在");
        }
        user.setPassword(passwords.encode(user.getPassword()));
        user.setStatus(user.getStatus() == null ? EnableStatus.ENABLED : user.getStatus());
        baseMapper.insert(user);
        user.setPassword(null);
        return user;
    }

    @Override
    public User update(User user) {
        if (user.getId() == null) {
            throw new BizException(ResultCode.PARAM_INVALID, "用户 id 不能为空");
        }
        if (user.getUsername() != null && existsUsername(user.getUsername(), user.getId())) {
            throw new BizException(ResultCode.PARAM_INVALID, "用户名已存在");
        }
        // 密码为空不更新密码
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            user.setPassword(null);
        } else {
            user.setPassword(passwords.encode(user.getPassword()));
        }
        baseMapper.updateById(user);
        return getById(user.getId());
    }

    @Override
    public boolean deleteById(Long id) {
        return baseMapper.deleteById(id) > 0;
    }

    @Override
    public List<Long> listRoleIds(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return userRoleMapper.selectRoleIdsByUserId(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(Long userId, List<Long> roleIds) {
        if (userId == null) {
            return;
        }
        // 先删后插在同一事务内，避免中间态脏数据
        userRoleMapper.deleteByUserId(userId);
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        List<UserRole> rows = new ArrayList<>(roleIds.size());
        for (Long roleId : roleIds) {
            UserRole row = new UserRole(null, userId, roleId);
            row.setId(associationIds.next(row));
            rows.add(row);
        }
        userRoleMapper.insertBatch(rows);
    }

    @Override
    public void resetPassword(Long userId, String newPassword) {
        getById(userId);
        passwords.validate(newPassword);
        passwords.replace(userId, newPassword);
    }

    private boolean existsUsername(String username, Long excludeId) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, username);
        if (excludeId != null) {
            wrapper.ne(User::getId, excludeId);
        }
        return baseMapper.selectCount(wrapper) > 0;
    }

    private void clearPassword(List<User> users) {
        if (users == null) {
            return;
        }
        users.forEach(u -> u.setPassword(null));
    }
}
