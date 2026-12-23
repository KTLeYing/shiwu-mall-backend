CREATE TABLE IF NOT EXISTS `shiwu_order_info` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `order_no` varchar(64) DEFAULT '' COMMENT '订单编号',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `request_key` varchar(128) DEFAULT '' COMMENT '请求幂等键',
  `request_fingerprint` varchar(64) DEFAULT '' COMMENT '请求摘要',
  `status` varchar(32) DEFAULT 'PENDING_PAYMENT' COMMENT '状态，PENDING_PAYMENT待支付，PENDING_SHIPMENT待发货，SHIPPED待收货，COMPLETED已完成，CANCELLED已取消，CLOSED已关闭',
  `total_amount` bigint DEFAULT 0 COMMENT '金额，单位分',
  `shipping_amount` bigint DEFAULT 0 COMMENT '金额，单位分',
  `pay_amount` bigint DEFAULT 0 COMMENT '金额，单位分',
  `recipient` varchar(64) DEFAULT '' COMMENT '收货人快照',
  `phone` varchar(32) DEFAULT '' COMMENT '收货手机快照',
  `address_text` varchar(1024) DEFAULT '' COMMENT '收货地址快照',
  `remark` varchar(256) DEFAULT '' COMMENT '订单备注',
  `expires_time` timestamp DEFAULT NULL COMMENT '业务时间，UTC',
  `paid_time` timestamp DEFAULT NULL COMMENT '业务时间，UTC',
  `shipped_time` timestamp DEFAULT NULL COMMENT '业务时间，UTC',
  `received_time` timestamp DEFAULT NULL COMMENT '业务时间，UTC',
  `carrier` varchar(64) DEFAULT '' COMMENT '物流承运商',
  `tracking_no` varchar(128) DEFAULT '' COMMENT '物流单号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  UNIQUE KEY `uk_member_id_request_key` (`member_id`,`request_key`),
  KEY `idx_member_id_status_create_time` (`member_id`,`status`,`create_time`),
  KEY `idx_status_expires_time` (`status`,`expires_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-订单模块-订单表';

CREATE TABLE IF NOT EXISTS `shiwu_order_item` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `order_id` bigint DEFAULT 0 COMMENT '关联标识',
  `product_id` bigint DEFAULT 0 COMMENT '关联标识',
  `sku_id` bigint DEFAULT 0 COMMENT '关联标识',
  `image_id` bigint DEFAULT 0 COMMENT '关联标识',
  `name` varchar(128) DEFAULT '' COMMENT '商品名称快照',
  `price` bigint DEFAULT 0 COMMENT '单价，单位分',
  `quantity` int DEFAULT 0 COMMENT '购买数量',
  `amount` bigint DEFAULT 0 COMMENT '行金额，单位分',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-订单模块-商品快照表';

CREATE TABLE IF NOT EXISTS `shiwu_order_operation` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `order_id` bigint DEFAULT 0 COMMENT '订单ID',
  `action` varchar(32) DEFAULT '' COMMENT '操作编码',
  `description` varchar(256) DEFAULT '' COMMENT '操作说明',
  `operator_id` varchar(64) DEFAULT '' COMMENT '操作者标识',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_order_id_create_time` (`order_id`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-订单模块-操作记录表';

CREATE TABLE IF NOT EXISTS `shiwu_inventory_reservation` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `order_id` bigint DEFAULT 0 COMMENT '关联标识',
  `product_id` bigint DEFAULT 0 COMMENT '关联标识',
  `sku_id` bigint DEFAULT 0 COMMENT '关联标识',
  `quantity` int DEFAULT 0 COMMENT '预占数量',
  `status` varchar(16) DEFAULT 'HOLD' COMMENT '状态，HOLD预占，CONFIRMED确认，RELEASED释放',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_id_sku_id` (`order_id`,`sku_id`),
  KEY `idx_sku_id_status` (`sku_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-库存模块-订单预占表';

CREATE TABLE IF NOT EXISTS `shiwu_inventory_log` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `sku_id` bigint DEFAULT 0 COMMENT '关联标识',
  `order_id` bigint DEFAULT 0 COMMENT '关联标识',
  `action` varchar(16) DEFAULT '' COMMENT '动作，RESERVE预占，CONFIRM确认，RELEASE释放，ADJUST调整',
  `quantity` int DEFAULT 0 COMMENT '变更数量或变更后库存',
  `stock` int DEFAULT 0 COMMENT '变更数量或变更后库存',
  `reserved_stock` int DEFAULT 0 COMMENT '变更数量或变更后库存',
  `reason` varchar(256) DEFAULT '' COMMENT '变更原因',
  `operator_id` varchar(64) DEFAULT '' COMMENT '操作者标识',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_sku_id_create_time` (`sku_id`,`create_time`),
  KEY `idx_order_id_action` (`order_id`,`action`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-库存模块-流水表';
