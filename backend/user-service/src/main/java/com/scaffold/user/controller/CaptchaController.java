package com.scaffold.user.controller;

import com.scaffold.common.api.Result;
import com.scaffold.user.security.LoginCaptcha;
import com.scaffold.user.security.LoginCaptchaChallenge;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录挑战端点。客户端通过显式状态判断是否需要填写验证码。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "验证码", description = "登录图形验证码")
public class CaptchaController {

    private final LoginCaptcha loginCaptcha;

    @GetMapping("/captcha")
    @Operation(summary = "获取登录挑战", description = "启用时返回验证码 id 与图片；关闭时只返回 required=false")
    public Result<LoginCaptchaChallenge> captcha() {
        return Result.success(loginCaptcha.challenge());
    }
}
