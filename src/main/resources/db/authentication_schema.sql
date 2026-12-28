-- 登录鉴权建表脚本，首次初始化数据库时手动执行

CREATE TABLE `shiwu_member_user` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `username` varchar(32) DEFAULT '' COMMENT '会员用户名',
  `password_hash` varchar(128) DEFAULT '' COMMENT '密码摘要',
  `nickname` varchar(64) DEFAULT '' COMMENT '会员昵称',
  `member_no` varchar(32) DEFAULT NULL COMMENT '不可变随机会员展示编号',
  `profile_version` int DEFAULT 0 COMMENT '资料并发版本',
  `email` varchar(256) DEFAULT NULL COMMENT '通知邮箱',
  `phone` varchar(32) DEFAULT NULL COMMENT '大陆手机号',
  `gender` varchar(16) DEFAULT NULL COMMENT '性别，MALE男 FEMALE女 UNDISCLOSED保密',
  `birthday` date DEFAULT NULL COMMENT '会员生日',
  `email_notification_enabled` tinyint DEFAULT 1 COMMENT '邮件通知开关，1开启0关闭',
  `contact_version` int DEFAULT 0 COMMENT '联系资料并发版本',
  `status` tinyint DEFAULT 1 COMMENT '账号状态，1：启用，0：禁用',
  `auth_version` bigint DEFAULT 0 COMMENT '认证版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  UNIQUE KEY `uk_member_no` (`member_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员模块-会员账号表';

CREATE TABLE IF NOT EXISTS `shiwu_member_avatar` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT NULL COMMENT '会员ID',
  `content_type` varchar(32) DEFAULT '' COMMENT '真实图片类型',
  `content` mediumblob DEFAULT NULL COMMENT '安全重编码后的当前头像内容',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员模块-会员头像表';

CREATE TABLE `shiwu_admin_user` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `username` varchar(32) DEFAULT '' COMMENT '管理员用户名',
  `password_hash` varchar(128) DEFAULT '' COMMENT '密码摘要',
  `display_name` varchar(64) DEFAULT '' COMMENT '管理员名称',
  `status` tinyint DEFAULT 1 COMMENT '账号状态，1：启用，0：禁用',
  `auth_version` bigint DEFAULT 0 COMMENT '认证版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-管理员账号表';

CREATE TABLE `shiwu_admin_role` (
  `id` bigint NOT NULL COMMENT '主键ID',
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
  UNIQUE KEY `uk_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-角色表';

CREATE TABLE `shiwu_admin_permission` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `code` varchar(128) DEFAULT '' COMMENT '权限编码',
  `name` varchar(64) DEFAULT '' COMMENT '权限名称',
  `module` varchar(32) DEFAULT '' COMMENT '所属业务模块',
  `description` varchar(256) DEFAULT '' COMMENT '权限描述',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-权限表';

CREATE TABLE `shiwu_admin_user_role` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `user_id` bigint DEFAULT 0 COMMENT '管理员ID',
  `role_id` bigint DEFAULT 0 COMMENT '角色ID',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id_role_id` (`user_id`, `role_id`),
  KEY `idx_role_id` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-管理员角色关联表';

CREATE TABLE `shiwu_admin_role_permission` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `role_id` bigint DEFAULT 0 COMMENT '角色ID',
  `permission_id` bigint DEFAULT 0 COMMENT '权限ID',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_id_permission_id` (`role_id`, `permission_id`),
  KEY `idx_permission_id` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-角色权限关联表';

CREATE TABLE `shiwu_admin_menu` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `parent_id` bigint DEFAULT 0 COMMENT '父菜单ID，0：根节点',
  `name` varchar(64) DEFAULT '' COMMENT '菜单名称',
  `module` varchar(32) DEFAULT '' COMMENT '所属业务模块编码',
  `route_name` varchar(64) DEFAULT '' COMMENT '前端路由标识',
  `route_path` varchar(256) DEFAULT '' COMMENT '前端路由路径',
  `permission_code` varchar(128) DEFAULT '' COMMENT '访问所需权限编码',
  `sort_order` int DEFAULT 0 COMMENT '排序值',
  `status` tinyint DEFAULT 1 COMMENT '菜单状态，1：启用，0：禁用',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_route_name` (`route_name`),
  KEY `idx_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-菜单表';

CREATE TABLE `shiwu_admin_audit_log` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `operator_id` varchar(64) DEFAULT '' COMMENT '操作人ID',
  `operator_username` varchar(32) DEFAULT '' COMMENT '操作人用户名',
  `operator_role_codes` varchar(256) DEFAULT '' COMMENT '操作人角色编码，逗号分隔',
  `module` varchar(32) DEFAULT '' COMMENT '业务模块',
  `action` varchar(64) DEFAULT '' COMMENT '操作动作',
  `target_type` varchar(64) DEFAULT '' COMMENT '操作目标类型',
  `target_id` varchar(64) DEFAULT '' COMMENT '操作目标ID，批量操作时可为空',
  `operation_summary` varchar(256) DEFAULT '' COMMENT '操作摘要',
  `request_data` varchar(4096) DEFAULT '' COMMENT '脱敏后的请求数据',
  `result_code` int DEFAULT 0 COMMENT '业务结果码，0：成功，-1：系统异常',
  `result_message` varchar(256) DEFAULT '' COMMENT '操作结果说明',
  `request_id` varchar(64) DEFAULT '' COMMENT '请求编号',
  `uri` varchar(256) DEFAULT '' COMMENT '请求路径',
  `client_ip` varchar(64) DEFAULT '' COMMENT '客户端IP',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_operator_id` (`operator_id`),
  KEY `idx_target_type_target_id` (`target_type`, `target_id`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-管理模块-后台操作审计日志表';

-- 已有环境执行此脚本，仅创建新增绑定表；不修改普通联系邮箱唯一性
CREATE TABLE IF NOT EXISTS `shiwu_member_verified_email` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT NULL COMMENT '会员ID',
  `verified_email` varchar(256) DEFAULT NULL COMMENT '规范化的已验证邮箱',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id` (`member_id`),
  UNIQUE KEY `uk_verified_email` (`verified_email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员-已验证邮箱表';
