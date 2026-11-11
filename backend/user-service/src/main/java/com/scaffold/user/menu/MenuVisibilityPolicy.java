package com.scaffold.user.menu;

import com.scaffold.user.entity.Permission;

/** A deployment-level filter applied after RBAC. It cannot grant access. */
@FunctionalInterface
public interface MenuVisibilityPolicy {
    boolean isVisible(Permission menu);
}
