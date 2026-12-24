INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6601,'coupon:read','查看优惠券','COUPON','查询优惠券模板','SYSTEM','SYSTEM'),
  (6602,'coupon:write','维护优惠券','COUPON','创建和启停优惠券模板','SYSTEM','SYSTEM'),
  (6603,'coupon:grant','发放优惠券','COUPON','向指定会员发放优惠券','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (10006,0,'营销模块','COUPON','marketing-group','','',60,1,'SYSTEM','SYSTEM'),
  (6601,10006,'优惠券','COUPON','coupons','/coupons','coupon:read',10,1,'SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 660000 + p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('coupon:read','coupon:write','coupon:grant')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
