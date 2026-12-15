package com.scaffold.user.log;

import com.scaffold.audit.log.AuditAutoConfiguration;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.menu.MenuVisibilityPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class AuditMenuVisibility implements MenuVisibilityPolicy {
    private final boolean enabled;

    public AuditMenuVisibility(@Value("${" + AuditAutoConfiguration.ENABLED_PROPERTY + ":true}") String value) {
        enabled = Boolean.parseBoolean(value);
    }

    @Override
    public boolean isVisible(Permission menu) {
        return enabled || (!"menu:operation-log".equals(menu.getCode()) && !"menu:login-log".equals(menu.getCode())
                && !"/operation-log".equals(menu.getPath()) && !"/login-log".equals(menu.getPath()));
    }
}
