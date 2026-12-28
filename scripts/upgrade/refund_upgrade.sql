-- 已有售后表补充申请轮次、完整原因长度及商品退款保护查询索引，可重复执行

SET @refund_version_exists = (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_refund_info' AND column_name='version');

SET @refund_version_sql = IF(@refund_version_exists=0, 'ALTER TABLE `shiwu_refund_info` ADD COLUMN `version` int DEFAULT 0 COMMENT ''申请轮次版本，重新申请递增''', 'SELECT 1');

PREPARE refund_version_stmt FROM @refund_version_sql;

EXECUTE refund_version_stmt;

DEALLOCATE PREPARE refund_version_stmt;

ALTER TABLE `shiwu_refund_operation` MODIFY COLUMN `description` varchar(512) DEFAULT '' COMMENT '含完整原因的操作说明';

SET @refund_product_index = (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='shiwu_inventory_reservation' AND index_name='idx_product_id_status');

SET @refund_product_sql = IF(@refund_product_index=0, 'ALTER TABLE `shiwu_inventory_reservation` ADD INDEX `idx_product_id_status` (`product_id`,`status`)', 'SELECT 1');

PREPARE refund_product_stmt FROM @refund_product_sql;

EXECUTE refund_product_stmt;

DEALLOCATE PREPARE refund_product_stmt;
