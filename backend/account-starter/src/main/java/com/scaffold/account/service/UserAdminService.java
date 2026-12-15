package com.scaffold.account.service;

import com.scaffold.account.entity.User;
import com.scaffold.common.api.PageQuery;
import com.scaffold.common.api.PageResult;

import java.util.List;

/** Administrative maintenance of accounts and their role assignments. */
public interface UserAdminService {
    PageResult<User> page(PageQuery query, String keyword);

    User getById(Long id);

    User create(User user);

    User update(User user);

    boolean deleteById(Long id);

    List<Long> listRoleIds(Long userId);

    void assignRoles(Long userId, List<Long> roleIds);

    void resetPassword(Long userId, String newPassword);
}
