CREATE TABLE IF NOT EXISTS `shiwu_member_favorite` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `product_id` bigint DEFAULT 0 COMMENT '商品ID',
  `product_name` varchar(128) DEFAULT '' COMMENT '商品名称快照',
  `cover_id` bigint DEFAULT 0 COMMENT '封面图片ID快照',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id_product_id` (`member_id`, `product_id`),
  KEY `idx_member_id_create_time_id` (`member_id`, `create_time`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员-商品收藏表';

CREATE TABLE IF NOT EXISTS `shiwu_member_browse` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `product_id` bigint DEFAULT 0 COMMENT '商品ID',
  `product_name` varchar(128) DEFAULT '' COMMENT '商品名称快照',
  `cover_id` bigint DEFAULT 0 COMMENT '封面图片ID快照',
  `visited_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近浏览UTC时间',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id_product_id` (`member_id`, `product_id`),
  KEY `idx_member_id_visited_time_id` (`member_id`, `visited_time`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员-最近浏览表';
