-- 登录鉴权建表脚本，首次初始化数据库时手动执行

CREATE TABLE `shiwu_member_user` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `username` varchar(32) DEFAULT '' COMMENT '会员用户名',
  `password_hash` varchar(100) DEFAULT '' COMMENT '密码摘要',
  `nickname` varchar(64) DEFAULT '' COMMENT '会员昵称',
  `status` tinyint DEFAULT 1 COMMENT '账号状态，1：启用，0：禁用',
  `auth_version` bigint(20) DEFAULT 0 COMMENT '认证版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_member_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员模块-会员账号表';

CREATE TABLE `shiwu_admin_user` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `username` varchar(32) DEFAULT '' COMMENT '管理员用户名',
  `password_hash` varchar(100) DEFAULT '' COMMENT '密码摘要',
  `display_name` varchar(64) DEFAULT '' COMMENT '管理员名称',
  `status` tinyint DEFAULT 1 COMMENT '账号状态，1：启用，0：禁用',
  `auth_version` bigint(20) DEFAULT 0 COMMENT '认证版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_admin_user_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-管理员账号表';

CREATE TABLE `shiwu_admin_role` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `code` varchar(64) DEFAULT '' COMMENT '角色编码',
  `name` varchar(64) DEFAULT '' COMMENT '角色名称',
  `status` tinyint DEFAULT 1 COMMENT '角色状态，1：启用，0：禁用',
  `built_in` tinyint DEFAULT 0 COMMENT '内置角色，1：是，0：否',
  `sort_order` int DEFAULT 0 COMMENT '排序值',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_admin_role_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-角色表';

CREATE TABLE `shiwu_admin_permission` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `code` varchar(100) DEFAULT '' COMMENT '权限编码',
  `name` varchar(64) DEFAULT '' COMMENT '权限名称',
  `module` varchar(32) DEFAULT '' COMMENT '所属业务模块',
  `description` varchar(255) DEFAULT '' COMMENT '权限描述',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_admin_permission_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-权限表';

CREATE TABLE `shiwu_admin_user_role` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `user_id` bigint(20) DEFAULT 0 COMMENT '管理员ID',
  `role_id` bigint(20) DEFAULT 0 COMMENT '角色ID',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_admin_user_role_relation` (`user_id`, `role_id`),
  KEY `idx_shiwu_admin_user_role_role_id` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-管理员角色关联表';

CREATE TABLE `shiwu_admin_role_permission` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `role_id` bigint(20) DEFAULT 0 COMMENT '角色ID',
  `permission_id` bigint(20) DEFAULT 0 COMMENT '权限ID',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_admin_role_permission_relation` (`role_id`, `permission_id`),
  KEY `idx_shiwu_admin_role_permission_permission_id` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-角色权限关联表';

CREATE TABLE `shiwu_admin_menu` (
  `id` bigint(20) NOT NULL COMMENT '主键ID',
  `parent_id` bigint(20) DEFAULT 0 COMMENT '父菜单ID，0：根节点',
  `name` varchar(64) DEFAULT '' COMMENT '菜单名称',
  `route_name` varchar(64) DEFAULT '' COMMENT '前端路由标识',
  `route_path` varchar(255) DEFAULT '' COMMENT '前端路由路径',
  `permission_code` varchar(100) DEFAULT '' COMMENT '访问所需权限编码',
  `sort_order` int DEFAULT 0 COMMENT '排序值',
  `status` tinyint DEFAULT 1 COMMENT '菜单状态，1：启用，0：禁用',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shiwu_admin_menu_route_name` (`route_name`),
  KEY `idx_shiwu_admin_menu_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-菜单表';
