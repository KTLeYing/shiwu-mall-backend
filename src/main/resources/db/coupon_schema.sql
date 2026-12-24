CREATE TABLE IF NOT EXISTS `shiwu_coupon_template` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `name` varchar(128) DEFAULT '' COMMENT '优惠券名称',
  `threshold_amount` bigint DEFAULT 0 COMMENT '满减门槛，整数分',
  `discount_amount` bigint DEFAULT 0 COMMENT '减免金额，整数分且小于门槛',
  `total_count` int DEFAULT 0 COMMENT '发放总量，最多一百万',
  `issued_count` int DEFAULT 0 COMMENT '已发放数量',
  `start_time` timestamp DEFAULT NULL COMMENT '领取及使用开始时间，UTC',
  `end_time` timestamp DEFAULT NULL COMMENT '领取及使用结束时间，UTC，不含此刻',
  `status` tinyint DEFAULT 1 COMMENT '状态，1：启用，0：禁用',
  `version` int DEFAULT 0 COMMENT '模板启停版本',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_status_start_time_end_time` (`status`,`start_time`,`end_time`),
  KEY `idx_create_time_id` (`create_time`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-优惠券模块-模板表';

CREATE TABLE IF NOT EXISTS `shiwu_coupon_member` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `template_id` bigint DEFAULT 0 COMMENT '模板ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `status` varchar(32) DEFAULT 'AVAILABLE' COMMENT '状态，AVAILABLE可用，LOCKED锁定，USED已核销',
  `order_id` bigint DEFAULT 0 COMMENT '锁定或核销订单ID',
  `used_time` timestamp DEFAULT NULL COMMENT '核销时间，UTC',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_template_id_member_id` (`template_id`,`member_id`),
  KEY `idx_member_id_status_id` (`member_id`,`status`,`id`),
  KEY `idx_order_id_status` (`order_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-优惠券模块-会员券表';
