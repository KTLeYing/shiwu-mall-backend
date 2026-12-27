-- 运营效率追加权限，可重复执行；新权限默认分配给超级管理员

INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6801,'inventory:warning','配置库存预警','INVENTORY','维护规格库存预警阈值','SYSTEM','SYSTEM'),
  (6802,'order:export','导出订单','ORDER','按筛选条件导出订单','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 680000+p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('inventory:warning','order:export')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
