package com.scaffold.user.log;

import com.scaffold.user.entity.Permission;
import com.scaffold.user.menu.MenuVisibilityPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class AuditMenuVisibility implements MenuVisibilityPolicy {
    private final boolean enabled;

    public AuditMenuVisibility(@Value("${" + AuditEnabled.PROPERTY + ":true}") String value) {
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new IllegalArgumentException(AuditEnabled.PROPERTY + " must be true or false");
        }
        enabled = Boolean.parseBoolean(value);
    }

    @Override
    public boolean isVisible(Permission menu) {
        return enabled || (!"menu:operation-log".equals(menu.getCode()) && !"menu:login-log".equals(menu.getCode())
                && !"/operation-log".equals(menu.getPath()) && !"/login-log".equals(menu.getPath()));
    }
}
