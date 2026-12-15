package com.scaffold.account.service;

import com.scaffold.account.dto.ProfileUpdateRequest;
import com.scaffold.account.entity.User;
import com.scaffold.auth.model.LoginUser;

/** Account reads and self-service used by authentication and the current-user routes. */
public interface UserService {
    User getProfile(Long userId);

    User updateProfile(Long userId, ProfileUpdateRequest request);

    void changePassword(Long userId, String oldPassword, String newPassword);

    LoginUser loadUserByUsername(String username);
}
