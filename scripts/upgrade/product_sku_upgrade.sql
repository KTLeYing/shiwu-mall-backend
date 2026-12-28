-- 商品多规格升级：仅新增字段和调整组合索引，不删除或重建任何业务数据
-- 使用当前数据库元数据判断，允许重复执行；已有默认 SKU 的 ID、库存与预占保持不变

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_product_item' AND column_name='specifications_json'), 'SELECT 1', 'ALTER TABLE `shiwu_product_item` ADD COLUMN `specifications_json` text DEFAULT NULL COMMENT ''有序规格维度JSON，空值表示无规格''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND column_name='spec_key'), 'SELECT 1', 'ALTER TABLE `shiwu_product_sku` ADD COLUMN `spec_key` varchar(256) COLLATE utf8mb4_bin DEFAULT '''' COMMENT ''长度前缀编码的规格组合唯一键''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND column_name='spec_values_json'), 'SELECT 1', 'ALTER TABLE `shiwu_product_sku` ADD COLUMN `spec_values_json` text DEFAULT NULL COMMENT ''有序规格组合值JSON''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND column_name='status'), 'SELECT 1', 'ALTER TABLE `shiwu_product_sku` ADD COLUMN `status` tinyint DEFAULT 1 COMMENT ''状态，1：启用，0：停用''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND column_name='reserved_stock'), 'SELECT 1', 'ALTER TABLE `shiwu_product_sku` ADD COLUMN `reserved_stock` int DEFAULT 0 COMMENT ''预占库存''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND column_name='name' AND character_maximum_length>=128), 'SELECT 1', 'ALTER TABLE `shiwu_product_sku` MODIFY COLUMN `name` varchar(128) DEFAULT ''默认规格'' COMMENT ''规格名称''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND index_name='uk_product_id_spec_key'), 'SELECT 1', 'ALTER TABLE `shiwu_product_sku` ADD UNIQUE KEY `uk_product_id_spec_key` (`product_id`,`spec_key`)');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='shiwu_product_sku' AND index_name='uk_product_id'), 'ALTER TABLE `shiwu_product_sku` DROP INDEX `uk_product_id`', 'SELECT 1');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;

SET @sku_upgrade_sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_order_item' AND column_name='sku_name'), 'SELECT 1', 'ALTER TABLE `shiwu_order_item` ADD COLUMN `sku_name` varchar(128) DEFAULT ''默认规格'' COMMENT ''下单规格名称快照''');
PREPARE sku_upgrade_statement FROM @sku_upgrade_sql;
EXECUTE sku_upgrade_statement;
DEALLOCATE PREPARE sku_upgrade_statement;
