package com.scaffold.account.controller;

import com.scaffold.auth.annotation.RequirePermission;
import com.scaffold.common.api.PageQuery;
import com.scaffold.common.api.PageResult;
import com.scaffold.common.api.Result;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.log.OperationLog;
import com.scaffold.account.dto.ResetPasswordRequest;
import com.scaffold.account.entity.User;
import com.scaffold.account.service.UserAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@Tag(name = "用户管理", description = "用户维护与角色分配")
public class UserAdminController {

    private final UserAdminService userService;

    @GetMapping("/list")
    @Operation(summary = "分页查询用户")
    @RequirePermission("api:user:list")
    public Result<PageResult<User>> page(PageQuery query,
                                        @RequestParam(required = false) String keyword) {
        return Result.success(userService.page(query, keyword));
    }

    @GetMapping("/{id}")
    @Operation(summary = "按 id 查询用户")
    @RequirePermission("api:user:list")
    public Result<User> get(@PathVariable Long id) {
        return Result.success(userService.getById(id));
    }

    @PostMapping
    @Operation(summary = "创建用户")
    @RequirePermission("user:create")
    @OperationLog(module = "用户管理", action = "新增", description = "创建用户")
    public Result<User> create(@RequestBody User user) {
        return Result.success(userService.create(user));
    }

    @PutMapping
    @Operation(summary = "更新用户")
    @RequirePermission("user:update")
    @OperationLog(module = "用户管理", action = "修改", description = "更新用户")
    public Result<User> update(@RequestBody User user) {
        return Result.success(userService.update(user));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除用户")
    @RequirePermission("user:delete")
    @OperationLog(module = "用户管理", action = "删除", description = "删除用户")
    public Result<Void> delete(@PathVariable Long id) {
        return userService.deleteById(id) ? Result.success() : Result.fail(ResultCode.FAIL);
    }

    @GetMapping("/{id}/roles")
    @Operation(summary = "查询用户已分配的角色 id 列表")
    @RequirePermission("user:assign-role")
    public Result<List<Long>> listRoles(@PathVariable("id") Long userId) {
        return Result.success(userService.listRoleIds(userId));
    }

    @PutMapping("/{id}/roles")
    @Operation(summary = "为用户分配角色（全量替换）")
    @RequirePermission("user:assign-role")
    @OperationLog(module = "用户管理", action = "分配角色", description = "为用户分配角色")
    public Result<Void> assignRoles(@PathVariable("id") Long userId, @RequestBody List<Long> roleIds) {
        userService.assignRoles(userId, roleIds);
        return Result.success();
    }

    @PutMapping("/{id}/password/reset")
    @Operation(summary = "重置用户密码（管理员，无需原密码）")
    @RequirePermission("user:reset-password")
    @OperationLog(module = "用户管理", action = "重置密码", description = "管理员重置用户密码")
    public Result<Void> resetPassword(@PathVariable("id") Long userId,
                                     @RequestBody ResetPasswordRequest body) {
        userService.resetPassword(userId, body.newPassword());
        return Result.success();
    }
}
