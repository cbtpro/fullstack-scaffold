package com.scaffold.user.account;

import com.scaffold.account.AccountAutoConfiguration;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.menu.MenuVisibilityPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public final class AccountAdminMenuVisibility implements MenuVisibilityPolicy {
    private static final Set<String> MENU_CODES = Set.of(
            "menu:user", "menu:role", "menu:permission", "menu:permission-group");
    private static final Set<String> MENU_PATHS = Set.of("/user", "/role", "/permission", "/permission-group");

    private final boolean enabled;

    public AccountAdminMenuVisibility(@Value("${" + AccountAutoConfiguration.ADMIN_ENABLED + ":true}") String value) {
        enabled = Boolean.parseBoolean(value);
    }

    @Override
    public boolean isVisible(Permission menu) {
        if (enabled) {
            return true;
        }
        String code = menu.getCode();
        String path = menu.getPath();
        return (code == null || !MENU_CODES.contains(code)) && (path == null || !MENU_PATHS.contains(path));
    }
}
