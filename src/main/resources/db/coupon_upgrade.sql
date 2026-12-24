-- 已有环境优惠券订单快照升级，可重复执行；再执行 coupon_schema.sql 和 coupon_init.sql

SET @coupon_column_exists = (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_order_info' AND column_name='coupon_id');

SET @coupon_column_sql = IF(@coupon_column_exists=0, 'ALTER TABLE `shiwu_order_info` ADD COLUMN `coupon_id` varchar(64) DEFAULT '''' COMMENT ''会员优惠券ID快照，空字符串表示无券''', 'SELECT 1');

PREPARE coupon_column_stmt FROM @coupon_column_sql;

EXECUTE coupon_column_stmt;

DEALLOCATE PREPARE coupon_column_stmt;

SET @coupon_column_exists = (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_order_info' AND column_name='coupon_name');

SET @coupon_column_sql = IF(@coupon_column_exists=0, 'ALTER TABLE `shiwu_order_info` ADD COLUMN `coupon_name` varchar(128) DEFAULT '''' COMMENT ''优惠券名称快照''', 'SELECT 1');

PREPARE coupon_column_stmt FROM @coupon_column_sql;

EXECUTE coupon_column_stmt;

DEALLOCATE PREPARE coupon_column_stmt;

SET @coupon_column_exists = (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shiwu_order_info' AND column_name='discount_amount');

SET @coupon_column_sql = IF(@coupon_column_exists=0, 'ALTER TABLE `shiwu_order_info` ADD COLUMN `discount_amount` bigint DEFAULT 0 COMMENT ''优惠金额快照，单位分''', 'SELECT 1');

PREPARE coupon_column_stmt FROM @coupon_column_sql;

EXECUTE coupon_column_stmt;

DEALLOCATE PREPARE coupon_column_stmt;

