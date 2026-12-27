-- 运营看板与会员管理初始化及已有环境升级脚本
-- 在认证、商品、交易初始化完成后手动执行，可重复执行，不包含账号凭据

INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6401,'member:read','查看会员','MEMBER','查询会员、详情与订单统计','SYSTEM','SYSTEM'),
  (6402,'member:status','启停会员','MEMBER','修改会员状态并使旧会话失效','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`)
VALUES (10005,0,'会员模块','MEMBER','member-group','','',50,1,'SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`)
SELECT 6401,m.id,'会员管理','MEMBER','members','/members','member:read',10,1,'SYSTEM','SYSTEM'
FROM `shiwu_admin_menu` m WHERE m.route_name='member-group';

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 640000+p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('member:read','member:status')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
