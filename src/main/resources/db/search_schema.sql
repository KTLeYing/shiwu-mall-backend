CREATE TABLE IF NOT EXISTS `shiwu_search_history` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT 0 COMMENT '会员ID',
  `keyword` varchar(128) COLLATE utf8mb4_bin DEFAULT '' COMMENT '规范化搜索词',
  `create_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间',
  `update_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id_keyword` (`member_id`, `keyword`),
  KEY `idx_member_id_update_time_id` (`member_id`, `update_time`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-搜索-搜索历史表';

CREATE TABLE IF NOT EXISTS `shiwu_search_hot_keyword` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `keyword` varchar(128) COLLATE utf8mb4_bin DEFAULT '' COMMENT '规范化搜索词',
  `status` tinyint DEFAULT 1 COMMENT '状态，1启用0停用',
  `sort_order` int DEFAULT 0 COMMENT '升序排序值',
  `version` int DEFAULT 0 COMMENT '编辑版本',
  `create_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间',
  `update_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_keyword` (`keyword`),
  KEY `idx_status_sort_order_id` (`status`, `sort_order`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-搜索-运营热门词表';

CREATE TABLE IF NOT EXISTS `shiwu_search_lock` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `name` varchar(64) DEFAULT '' COMMENT '锁用途',
  `create_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间',
  `update_time` timestamp(6) DEFAULT CURRENT_TIMESTAMP(6) COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-搜索-热门词公共锁表';

INSERT IGNORE INTO `shiwu_search_lock` (`id`,`name`,`create_by`,`update_by`) VALUES (1,'热门词总量公共锁','SYSTEM','SYSTEM');
