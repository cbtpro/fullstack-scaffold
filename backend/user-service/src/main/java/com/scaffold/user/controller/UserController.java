package com.scaffold.user.controller;

import com.scaffold.auth.AuthManager;
import com.scaffold.auth.model.UserInfo;
import com.scaffold.common.api.Result;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import com.scaffold.common.log.OperationLog;
import com.scaffold.user.dto.MenuNode;
import com.scaffold.user.dto.ProfileResponse;
import com.scaffold.account.dto.ProfileUpdateRequest;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.service.RbacService;
import com.scaffold.account.service.UserService;
import com.scaffold.user.util.MenuTreeBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 当前用户信息、菜单和本人资料。受 auth-starter 鉴权保护：未放行路径需带 token。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@Tag(name = "当前用户", description = "用户信息、个人资料和菜单下发")
public class UserController {

    private final UserService userService;
    private final AuthManager authManager;
    private final RbacService rbacService;

    @GetMapping("/info")
    @Operation(summary = "当前登录用户信息", description = "按请求头 token 解析")
    public Result<UserInfo> info(HttpServletRequest request) {
        String header = request.getHeader(authManager.getTokenHeaderName());
        String token = authManager.parseToken(header);
        if (token == null) {
            return Result.fail(ResultCode.UNAUTHORIZED);
        }
        return Result.success(authManager.getLoginUser(token));
    }

    @GetMapping("/menus")
    @Operation(summary = "当前登录用户菜单树", description = "按 token 解析 user id，下发其可见菜单")
    public Result<List<MenuNode>> menus(HttpServletRequest request) {
        String header = request.getHeader(authManager.getTokenHeaderName());
        String token = authManager.parseToken(header);
        if (token == null) {
            return Result.fail(ResultCode.UNAUTHORIZED);
        }
        UserInfo info = authManager.getLoginUser(token);
        if (info == null || info.getId() == null) {
            return Result.fail(ResultCode.UNAUTHORIZED);
        }
        List<Permission> flat = rbacService.listMenusByUserId(info.getId());
        return Result.success(MenuTreeBuilder.build(flat));
    }

    @GetMapping("/profile")
    @Operation(summary = "本人资料", description = "按 token 解析 user id，无需额外权限")
    public Result<ProfileResponse> profile(HttpServletRequest request) {
        return Result.success(ProfileResponse.from(userService.getProfile(currentUserId(request))));
    }

    @PutMapping("/profile")
    @Operation(summary = "维护本人资料", description = "仅允许修改昵称、邮箱、手机")
    @OperationLog(module = "个人中心", action = "修改资料", description = "维护本人资料")
    public Result<ProfileResponse> updateProfile(HttpServletRequest request,
                                                 @RequestBody ProfileUpdateRequest body) {
        return Result.success(ProfileResponse.from(userService.updateProfile(currentUserId(request), body)));
    }

    /**
     * 从请求头 token 解析当前登录用户 id，未认证直接抛业务异常。
     * 本人相关接口一律走此方法取 id，不接受请求体/路径传入的 id。
     */
    private Long currentUserId(HttpServletRequest request) {
        String header = request.getHeader(authManager.getTokenHeaderName());
        String token = authManager.parseToken(header);
        if (token == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        UserInfo info = authManager.getLoginUser(token);
        if (info == null || info.getId() == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        return info.getId();
    }
}
