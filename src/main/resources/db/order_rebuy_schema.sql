CREATE TABLE IF NOT EXISTS `shiwu_order_rebuy` (
  `id` bigint NOT NULL COMMENT '复购记录雪花主键ID',
  `member_id` bigint DEFAULT 0 COMMENT '发起复购的会员ID',
  `request_key` varchar(64) DEFAULT '' COMMENT '会员范围的复购请求UUID',
  `order_id` bigint DEFAULT 0 COMMENT '原订单ID',
  `result_json` text DEFAULT NULL COMMENT '首次复购的逐项结果JSON',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间，UTC',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间，UTC',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id_request_key` (`member_id`,`request_key`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-订单模块-整单复购记录表';
