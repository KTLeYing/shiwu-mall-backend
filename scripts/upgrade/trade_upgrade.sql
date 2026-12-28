ALTER TABLE `shiwu_product_sku` ADD COLUMN `reserved_stock` int DEFAULT 0 COMMENT '预占库存' AFTER `stock`;
