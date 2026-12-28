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
