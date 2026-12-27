CREATE TABLE IF NOT EXISTS `shiwu_inventory_warning` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `sku_id` bigint DEFAULT 0 COMMENT '商品规格ID',
  `threshold` int DEFAULT 0 COMMENT '可用库存预警阈值',
  `enabled` tinyint DEFAULT 1 COMMENT '是否启用，1：启用，0：停用',
  `version` int DEFAULT 1 COMMENT '配置版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sku_id` (`sku_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-库存模块-预警配置表';
