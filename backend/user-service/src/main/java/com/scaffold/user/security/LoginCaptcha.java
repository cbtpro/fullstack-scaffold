package com.scaffold.user.security;

/** Challenge and validation policy for the login boundary. */
public interface LoginCaptcha {
    LoginCaptchaChallenge challenge();

    boolean verify(String captchaId, String captchaCode);
}
