CREATE TABLE IF NOT EXISTS `shiwu_payment_record` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `order_id` bigint DEFAULT 0 COMMENT '订单ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `amount` bigint DEFAULT 0 COMMENT '支付金额，单位分',
  `status` varchar(32) DEFAULT 'FAILED' COMMENT '状态，SUCCESS：支付成功，FAILED：支付失败',
  `success_order_id` bigint DEFAULT NULL COMMENT '成功时等于订单ID，失败时为空以允许重试',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_success_order_id` (`success_order_id`),
  KEY `idx_order_id_create_time_id` (`order_id`, `create_time`, `id`),
  KEY `idx_member_id` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-支付模块-支付记录表';
