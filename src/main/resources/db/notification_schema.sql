-- 通知消息与独立邮件投递任务，无外键

CREATE TABLE IF NOT EXISTS `shiwu_notification_message` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT NULL COMMENT '会员ID',
  `event_key` varchar(128) DEFAULT '' COMMENT '业务事件唯一键',
  `type` varchar(32) DEFAULT '' COMMENT 'SHIPMENT发货 REFUND_APPROVED退款成功 REFUND_REJECTED退款未通过',
  `title` varchar(128) DEFAULT '' COMMENT '消息标题',
  `content` varchar(512) DEFAULT '' COMMENT '仅订单号和结果的安全正文',
  `order_id` bigint DEFAULT NULL COMMENT '订单ID',
  `order_no` varchar(64) DEFAULT '' COMMENT '订单号',
  `read_time` timestamp DEFAULT NULL COMMENT '首次已读时间',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_key` (`event_key`),
  KEY `idx_member_id_read_time_create_time` (`member_id`,`read_time`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-通知模块-站内消息表';

CREATE TABLE IF NOT EXISTS `shiwu_notification_delivery` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `message_id` bigint DEFAULT NULL COMMENT '消息ID',
  `recipient` varchar(256) DEFAULT NULL COMMENT '事件时邮箱快照',
  `status` varchar(16) DEFAULT 'PENDING' COMMENT 'PENDING待发 SENDING发送 SENT成功 FAILED失败 SKIPPED跳过',
  `attempts` int DEFAULT 0 COMMENT '已尝试次数，最多五次',
  `next_attempt_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '下次重试时间',
  `lease_token` varchar(64) DEFAULT NULL COMMENT '数据库抢占令牌',
  `lease_until` timestamp DEFAULT NULL COMMENT '租约截止时间',
  `last_error` varchar(128) DEFAULT '' COMMENT '安全错误摘要，不保存原始异常',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_id` (`message_id`),
  KEY `idx_status_next_attempt_time` (`status`,`next_attempt_time`),
  KEY `idx_status_lease_until` (`status`,`lease_until`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-通知模块-邮件投递表';
