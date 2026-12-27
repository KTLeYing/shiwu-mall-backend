CREATE TABLE IF NOT EXISTS `shiwu_product_category` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `parent_id` bigint DEFAULT 0 COMMENT '父分类ID，0为顶级',
  `name` varchar(64) DEFAULT '' COMMENT '分类名称',
  `status` tinyint DEFAULT 1 COMMENT '状态，1：启用，0：停用',
  `sort_order` int DEFAULT 0 COMMENT '排序值',
  `version` int DEFAULT 0 COMMENT '编辑版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_parent_id_name` (`parent_id`,`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-商品模块-分类表';

CREATE TABLE IF NOT EXISTS `shiwu_product_item` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `category_id` bigint DEFAULT 0 COMMENT '分类ID',
  `name` varchar(128) DEFAULT '' COMMENT '商品名称',
  `subtitle` varchar(256) DEFAULT '' COMMENT '商品简述',
  `description` text DEFAULT NULL COMMENT '纯文本商品详情',
  `specifications_json` text DEFAULT NULL COMMENT '有序规格维度JSON，空值表示无规格',
  `status` varchar(16) DEFAULT 'OFF_SALE' COMMENT '商品状态，ON_SALE：上架，OFF_SALE：下架',
  `recommended` tinyint DEFAULT 0 COMMENT '首页推荐，1：是，0：否',
  `sort_order` int DEFAULT 0 COMMENT '排序值',
  `version` int DEFAULT 0 COMMENT '编辑版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_category_id_status` (`category_id`,`status`),
  KEY `idx_status_recommended_sort_order` (`status`,`recommended`,`sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-商品模块-商品表';

CREATE TABLE IF NOT EXISTS `shiwu_product_sku` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `product_id` bigint DEFAULT 0 COMMENT '商品ID',
  `name` varchar(128) DEFAULT '默认规格' COMMENT '规格名称',
  `spec_key` varchar(256) COLLATE utf8mb4_bin DEFAULT '' COMMENT '长度前缀编码的规格组合唯一键',
  `spec_values_json` text DEFAULT NULL COMMENT '有序规格组合值JSON',
  `status` tinyint DEFAULT 1 COMMENT '状态，1：启用，0：停用',
  `price` int DEFAULT 0 COMMENT '售价，单位分',
  `stock` int DEFAULT 0 COMMENT '可用库存',
  `reserved_stock` int DEFAULT 0 COMMENT '预占库存',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_id_spec_key` (`product_id`,`spec_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-商品模块-规格库存表';

CREATE TABLE IF NOT EXISTS `shiwu_product_image` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `content_type` varchar(32) DEFAULT '' COMMENT '服务端识别的图片类型',
  `content` mediumblob DEFAULT NULL COMMENT '共享存储的图片内容',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-商品模块-图片表';

CREATE TABLE IF NOT EXISTS `shiwu_product_gallery` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `product_id` bigint DEFAULT 0 COMMENT '商品ID',
  `image_id` bigint DEFAULT 0 COMMENT '图片ID',
  `sort_order` int DEFAULT 0 COMMENT '图片顺序，0为封面',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_id_sort_order` (`product_id`,`sort_order`),
  UNIQUE KEY `uk_product_id_image_id` (`product_id`,`image_id`),
  KEY `idx_image_id` (`image_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-商品模块-商品图片关联表';

CREATE TABLE IF NOT EXISTS `shiwu_product_banner` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `title` varchar(128) DEFAULT '' COMMENT '轮播标题',
  `image_id` bigint DEFAULT 0 COMMENT '图片ID',
  `product_id` bigint DEFAULT 0 COMMENT '关联商品ID，0表示无跳转',
  `status` tinyint DEFAULT 1 COMMENT '状态，1：启用，0：停用',
  `sort_order` int DEFAULT 0 COMMENT '排序值',
  `version` int DEFAULT 0 COMMENT '编辑版本号',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_status_sort_order` (`status`,`sort_order`),
  KEY `idx_product_id` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-商品模块-首页轮播图表';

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
