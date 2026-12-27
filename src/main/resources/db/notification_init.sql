-- 通用模块通知菜单与权限，可重复执行

SET @notification_new_permissions = (SELECT COUNT(*) FROM `shiwu_admin_permission` WHERE code IN ('notification:read','notification:retry'));

INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6901,'notification:read','查看消息通知','NOTIFICATION','查询通知与脱敏邮件投递任务','SYSTEM','SYSTEM'),
  (6902,'notification:retry','重试失败邮件','NOTIFICATION','仅允许人工重试失败邮件','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (6901,10001,'消息通知','NOTIFICATION','notifications','/notifications','notification:read',60,1,'SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 690000+p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('notification:read','notification:retry')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE @notification_new_permissions < 2 AND `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
