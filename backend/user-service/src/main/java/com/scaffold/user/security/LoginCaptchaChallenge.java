package com.scaffold.user.security;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Preserves captchaId and image for clients that predate the required flag. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginCaptchaChallenge(boolean required, String captchaId, String image) {}
