package com.scaffold.user.dictionary;

import com.scaffold.user.entity.Permission;
import com.scaffold.user.menu.MenuVisibilityPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class DictionaryMenuVisibility implements MenuVisibilityPolicy {
    private final boolean enabled;

    public DictionaryMenuVisibility(@Value("${" + DictionaryEnabled.PROPERTY + ":true}") String value) {
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new IllegalArgumentException(DictionaryEnabled.PROPERTY + " must be true or false");
        }
        enabled = Boolean.parseBoolean(value);
    }

    @Override
    public boolean isVisible(Permission menu) {
        return enabled || (!"menu:dict".equals(menu.getCode()) && !"/dict".equals(menu.getPath()));
    }
}
