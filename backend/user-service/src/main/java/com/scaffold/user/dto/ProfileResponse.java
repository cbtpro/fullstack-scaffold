package com.scaffold.user.dto;

import com.scaffold.account.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/** Public profile fields, independent of persistence and login-session details. */
public record ProfileResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, oneOf = {Long.class, String.class},
                description = "安全整数为数字，超出 JavaScript 安全范围时为字符串")
        Long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String username,
        @Schema(nullable = true) String nickname,
        @Schema(nullable = true) String email,
        @Schema(nullable = true) String phone,
        @Schema(nullable = true, description = "1 启用，0 禁用") Integer status,
        @Schema(nullable = true) LocalDateTime createTime,
        @Schema(nullable = true) LocalDateTime updateTime) {

    public static ProfileResponse from(User user) {
        return new ProfileResponse(user.getId(), user.getUsername(), user.getNickname(), user.getEmail(), user.getPhone(),
                user.getStatus() == null ? null : user.getStatus().getCode(), user.getCreateTime(), user.getUpdateTime());
    }
}
