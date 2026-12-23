INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6201,'order:read','查看订单','ORDER','查询订单、快照与操作记录','SYSTEM','SYSTEM'),
  (6202,'order:ship','订单发货','ORDER','填写物流公司和运单号完成发货','SYSTEM','SYSTEM'),
  (6301,'inventory:read','查看库存','INVENTORY','查询可用库存、预占库存及流水','SYSTEM','SYSTEM'),
  (6302,'inventory:write','调整库存','INVENTORY','记录原因并增减可用库存','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (10004,0,'交易模块','ORDER','trade-group','','',40,1,'SYSTEM','SYSTEM'),
  (6201,10004,'订单管理','ORDER','orders','/orders','order:read',10,1,'SYSTEM','SYSTEM'),
  (6301,10004,'库存管理','INVENTORY','inventory','/inventory','inventory:read',20,1,'SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 620000 + p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('order:read','order:ship','inventory:read','inventory:write')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
