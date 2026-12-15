package com.scaffold.account.menu;

import com.scaffold.account.entity.Permission;

/** A deployment-level filter applied after RBAC. It cannot grant access. */
@FunctionalInterface
public interface MenuVisibilityPolicy {
    boolean isVisible(Permission menu);
}
