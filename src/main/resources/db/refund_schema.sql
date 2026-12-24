CREATE TABLE IF NOT EXISTS `shiwu_refund_info` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `order_id` bigint DEFAULT 0 COMMENT '订单ID，每订单仅一条售后',
  `order_no` varchar(64) DEFAULT '' COMMENT '订单编号快照',
  `member_id` bigint DEFAULT 0 COMMENT '申请会员ID',
  `amount` bigint DEFAULT 0 COMMENT '原订单实付退款金额，整数分',
  `status` varchar(16) DEFAULT 'PENDING' COMMENT '状态，PENDING待审核，REJECTED已拒绝，REFUNDED已退款',
  `version` int DEFAULT 0 COMMENT '申请轮次，仅重新申请时递增，审核必须匹配',
  `reason` varchar(256) DEFAULT '' COMMENT '申请原因',
  `review_reason` varchar(256) DEFAULT '' COMMENT '最近一次审核说明',
  `review_time` timestamp DEFAULT NULL COMMENT '审核时间，UTC',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_id` (`order_id`),
  KEY `idx_member_id_status` (`member_id`,`status`),
  KEY `idx_status_create_time` (`status`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-售后模块-退款表';

CREATE TABLE IF NOT EXISTS `shiwu_refund_operation` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `refund_id` bigint DEFAULT 0 COMMENT '售后ID',
  `action` varchar(32) DEFAULT '' COMMENT '操作，APPLY申请，REAPPLY重申请，REJECTED拒绝，REFUNDED退款成功',
  `description` varchar(512) DEFAULT '' COMMENT '操作中文说明',
  `operator_id` varchar(64) DEFAULT '' COMMENT '操作者标识',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_refund_id_create_time` (`refund_id`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-售后模块-退款操作表';
