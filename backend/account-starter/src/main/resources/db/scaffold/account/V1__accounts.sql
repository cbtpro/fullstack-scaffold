CREATE TABLE IF NOT EXISTS `user` (
    `id`          BIGINT       NOT NULL COMMENT '主键（Snowflake）',
    `username`    VARCHAR(64)  NOT NULL COMMENT '用户名',
    `password`    VARCHAR(128) NOT NULL COMMENT '密码（加密存储）',
    `nickname`    VARCHAR(64)  DEFAULT NULL COMMENT '昵称',
    `email`       VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    `phone`       VARCHAR(32)  DEFAULT NULL COMMENT '手机号',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    `create_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_user_created` (`create_time` DESC, `id` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

CREATE TABLE IF NOT EXISTS `sys_role` (
    `id`          BIGINT       NOT NULL COMMENT '主键（Snowflake）',
    `code`        VARCHAR(64)  NOT NULL COMMENT '角色编码（业务唯一）',
    `name`        VARCHAR(64)  NOT NULL COMMENT '显示名',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    `sort`        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '描述',
    `create_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_code` (`code`),
    -- 列表查询实际按 sort ASC, id ASC 排序（RoleServiceImpl），索引必须与之一致
    KEY `idx_role_sort` (`sort` ASC, `id` ASC),
    KEY `idx_role_created` (`create_time` DESC, `id` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';

CREATE TABLE IF NOT EXISTS `sys_permission` (
    `id`          BIGINT       NOT NULL COMMENT '主键（Snowflake）',
    `parent_id`   BIGINT       NOT NULL DEFAULT 0 COMMENT '父节点 id，0 为根',
    `code`        VARCHAR(128) NOT NULL COMMENT '权限编码：menu:user / user:create / api:user:list',
    `name`        VARCHAR(64)  NOT NULL COMMENT '显示名',
    `type`        TINYINT      NOT NULL COMMENT '1菜单 2按钮 3接口',
    `path`        VARCHAR(255) DEFAULT NULL COMMENT '前端路由 path（菜单用）',
    `component`   VARCHAR(255) DEFAULT NULL COMMENT '前端组件相对路径（菜单用）',
    `icon`        VARCHAR(64)  DEFAULT NULL COMMENT '图标名（菜单用）',
    `sort`        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    `create_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_perm_code` (`code`),
    KEY `idx_perm_parent` (`parent_id`),
    -- 列表查询按 sort ASC, id ASC 排序（PermissionServiceImpl / PermissionMapper）
    KEY `idx_perm_sort` (`sort` ASC, `id` ASC),
    -- 菜单查询按 type=1 + status + deleted 过滤后取排序，覆盖 selectMenusByUserId
    KEY `idx_perm_type_status` (`type`, `status`, `deleted`),
    KEY `idx_perm_created` (`create_time` DESC, `id` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限表';

CREATE TABLE IF NOT EXISTS `sys_permission_group` (
    `id`          BIGINT       NOT NULL COMMENT '主键（Snowflake）',
    `code`        VARCHAR(64)  NOT NULL COMMENT '权限组编码（业务唯一）',
    `name`        VARCHAR(64)  NOT NULL COMMENT '显示名',
    `description` VARCHAR(255) DEFAULT NULL COMMENT '描述',
    `sort`        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    `create_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_code` (`code`),
    -- 列表查询按 sort ASC, id ASC 排序（PermissionGroupServiceImpl）
    KEY `idx_group_sort` (`sort` ASC, `id` ASC),
    KEY `idx_group_created` (`create_time` DESC, `id` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限组表';

CREATE TABLE IF NOT EXISTS `sys_user_role` (
    `id`      BIGINT NOT NULL COMMENT '主键（Snowflake）',
    `user_id` BIGINT NOT NULL COMMENT '用户 id',
    `role_id` BIGINT NOT NULL COMMENT '角色 id',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_role` (`user_id`, `role_id`),
    KEY `idx_ur_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色关联';

CREATE TABLE IF NOT EXISTS `sys_role_permission` (
    `id`            BIGINT NOT NULL COMMENT '主键（Snowflake）',
    `role_id`       BIGINT NOT NULL COMMENT '角色 id',
    `permission_id` BIGINT NOT NULL COMMENT '权限 id',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_perm` (`role_id`, `permission_id`),
    KEY `idx_rp_perm` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限关联';

CREATE TABLE IF NOT EXISTS `sys_permission_group_item` (
    `id`            BIGINT NOT NULL COMMENT '主键（Snowflake）',
    `group_id`      BIGINT NOT NULL COMMENT '权限组 id',
    `permission_id` BIGINT NOT NULL COMMENT '权限 id',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_perm` (`group_id`, `permission_id`),
    KEY `idx_pgi_perm` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限组-权限关联';

CREATE TABLE IF NOT EXISTS `sys_role_permission_group` (
    `id`       BIGINT NOT NULL COMMENT '主键（Snowflake）',
    `role_id`  BIGINT NOT NULL COMMENT '角色 id',
    `group_id` BIGINT NOT NULL COMMENT '权限组 id',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_group` (`role_id`, `group_id`),
    KEY `idx_rpg_group` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限组关联';
