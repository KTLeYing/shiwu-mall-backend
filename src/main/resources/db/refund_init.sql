INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6501,'refund:read','查看售后','REFUND','查询整单退款申请及历史','SYSTEM','SYSTEM'),
  (6502,'refund:review','审核售后','REFUND','审核通过或拒绝整单退款','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (10004,0,'交易模块','ORDER','trade-group','','',40,1,'SYSTEM','SYSTEM'),
  (6501,10004,'售后管理','REFUND','refunds','/refunds','refund:read',30,1,'SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 650000 + p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('refund:read','refund:review')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
