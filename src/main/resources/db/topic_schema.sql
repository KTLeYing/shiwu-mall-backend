CREATE TABLE IF NOT EXISTS `shiwu_operations_topic` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `title` varchar(64) DEFAULT '' COMMENT '专题标题',
  `description` varchar(512) DEFAULT '' COMMENT '专题简介',
  `image_id` bigint DEFAULT 0 COMMENT '封面图片ID',
  `status` tinyint DEFAULT 1 COMMENT '状态，1：启用，0：禁用',
  `sort_order` int DEFAULT 0 COMMENT '升序排序值',
  `starts_at` datetime DEFAULT NULL COMMENT 'UTC开始时间，包含此时刻',
  `ends_at` datetime DEFAULT NULL COMMENT 'UTC结束时间，不包含此时刻',
  `version` int DEFAULT 0 COMMENT '编辑版本',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_status_sort_order_id` (`status`, `sort_order`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-运营-专题表';

CREATE TABLE IF NOT EXISTS `shiwu_operations_topic_product` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `topic_id` bigint DEFAULT 0 COMMENT '专题ID',
  `product_id` bigint DEFAULT 0 COMMENT '商品ID',
  `sort_order` int DEFAULT 0 COMMENT '专题内升序排序值',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_topic_id_product_id` (`topic_id`, `product_id`),
  KEY `idx_topic_id_sort_order_id` (`topic_id`, `sort_order`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-运营-专题商品表';

CREATE TABLE IF NOT EXISTS `shiwu_operations_topic_lock` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `name` varchar(64) DEFAULT '' COMMENT '锁用途',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-运营-专题总量锁表';

INSERT IGNORE INTO `shiwu_operations_topic_lock` (`id`,`name`,`create_by`,`update_by`) VALUES (1,'专题总量公共锁','SYSTEM','SYSTEM');
