-- 已有MySQL环境补充看板时间查询索引，可重复执行

SET @ops_create_index = (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='shiwu_order_info' AND index_name='idx_create_time');

SET @ops_create_sql = IF(@ops_create_index=0, 'ALTER TABLE `shiwu_order_info` ADD INDEX `idx_create_time` (`create_time`)', 'SELECT 1');

PREPARE ops_create_stmt FROM @ops_create_sql;

EXECUTE ops_create_stmt;

DEALLOCATE PREPARE ops_create_stmt;

SET @ops_paid_index = (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='shiwu_order_info' AND index_name='idx_paid_time');

SET @ops_paid_sql = IF(@ops_paid_index=0, 'ALTER TABLE `shiwu_order_info` ADD INDEX `idx_paid_time` (`paid_time`)', 'SELECT 1');

PREPARE ops_paid_stmt FROM @ops_paid_sql;

EXECUTE ops_paid_stmt;

DEALLOCATE PREPARE ops_paid_stmt;
