-- 已有数据库菜单分组调整脚本，在认证及商品初始化完成后以 UTF-8 执行
-- 不修改已有页面的路由和权限编码，不删除自定义菜单，可重复执行

INSERT IGNORE INTO `shiwu_admin_menu` (
  `id`, `parent_id`, `name`, `module`, `route_name`, `route_path`, `permission_code`, `sort_order`, `status`, `create_by`, `update_by`
) VALUES
  (10001, 0, '通用模块', 'ADMIN', 'common-group', '', '', 10, 1, 'SYSTEM', 'SYSTEM'),
  (10002, 0, '商品模块', 'PRODUCT', 'product-group', '', '', 20, 1, 'SYSTEM', 'SYSTEM'),
  (10003, 0, '运营模块', 'OPERATIONS', 'operations-group', '', '', 30, 1, 'SYSTEM', 'SYSTEM'),
  (10011, 10001, '权限编目', 'ADMIN', 'permissions', '/permissions', 'admin:role:read', 30, 1, 'SYSTEM', 'SYSTEM'),
  (10012, 10001, '菜单管理', 'ADMIN', 'menus', '/menus', 'admin:role:read', 40, 1, 'SYSTEM', 'SYSTEM'),
  (10013, 10001, '操作审计', 'ADMIN', 'audit', '/audit', 'admin:role:read', 50, 1, 'SYSTEM', 'SYSTEM');

UPDATE `shiwu_admin_menu` child
JOIN `shiwu_admin_menu` parent ON parent.`route_name` = 'common-group'
SET child.`parent_id` = parent.`id`, child.`module` = 'ADMIN',
    child.`update_time` = CURRENT_TIMESTAMP, child.`update_by` = 'SYSTEM'
WHERE child.`route_name` IN ('accounts', 'roles', 'permissions', 'menus', 'audit');

UPDATE `shiwu_admin_menu` child
JOIN `shiwu_admin_menu` parent ON parent.`route_name` = 'product-group'
SET child.`parent_id` = parent.`id`, child.`module` = 'PRODUCT',
    child.`update_time` = CURRENT_TIMESTAMP, child.`update_by` = 'SYSTEM'
WHERE child.`route_name` IN ('products', 'categories');

UPDATE `shiwu_admin_menu` child
JOIN `shiwu_admin_menu` parent ON parent.`route_name` = 'operations-group'
SET child.`parent_id` = parent.`id`, child.`module` = 'OPERATIONS',
    child.`update_time` = CURRENT_TIMESTAMP, child.`update_by` = 'SYSTEM'
WHERE child.`route_name` = 'banners';

UPDATE `shiwu_admin_menu`
SET `parent_id` = 0, `sort_order` = 1, `update_time` = CURRENT_TIMESTAMP, `update_by` = 'SYSTEM'
WHERE `route_name` = 'workbench';
