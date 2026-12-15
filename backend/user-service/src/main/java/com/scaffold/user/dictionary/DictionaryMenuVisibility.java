package com.scaffold.user.dictionary;

import com.scaffold.dictionary.DictionaryAutoConfiguration;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.menu.MenuVisibilityPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class DictionaryMenuVisibility implements MenuVisibilityPolicy {
    private final boolean enabled;

    public DictionaryMenuVisibility(@Value("${" + DictionaryAutoConfiguration.ENABLED_PROPERTY + ":true}") String enabled) {
        this.enabled = Boolean.parseBoolean(enabled);
    }

    @Override
    public boolean isVisible(Permission menu) {
        return enabled || (!"menu:dict".equals(menu.getCode()) && !"/dict".equals(menu.getPath()));
    }
}
