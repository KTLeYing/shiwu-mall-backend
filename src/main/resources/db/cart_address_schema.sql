CREATE TABLE IF NOT EXISTS `shiwu_cart_item` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `product_id` bigint DEFAULT 0 COMMENT '商品ID',
  `sku_id` bigint DEFAULT 0 COMMENT '规格ID',
  `quantity` int DEFAULT 1 COMMENT '购买数量范围1至99',
  `selected` tinyint DEFAULT 1 COMMENT '选中状态1选中0未选中',
  `version` int DEFAULT 0 COMMENT '编辑版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id_sku_id` (`member_id`,`sku_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-购物车模块-会员购物车表';

CREATE TABLE IF NOT EXISTS `shiwu_member_address` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `recipient` varchar(32) DEFAULT '' COMMENT '收货人',
  `phone` varchar(11) DEFAULT '' COMMENT '手机号码',
  `province` varchar(64) DEFAULT '' COMMENT '省份',
  `city` varchar(64) DEFAULT '' COMMENT '城市',
  `district` varchar(64) DEFAULT '' COMMENT '区县',
  `detail_address` varchar(256) DEFAULT '' COMMENT '详细地址',
  `is_default` tinyint DEFAULT 0 COMMENT '默认状态1默认0非默认',
  `version` int DEFAULT 0 COMMENT '编辑版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_member_id_is_default` (`member_id`,`is_default`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员模块-收货地址表';
