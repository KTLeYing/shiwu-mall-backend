INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (6701,'review:read','查看商品评价','REVIEW','分页查询商品评价','SYSTEM','SYSTEM'),
  (6702,'review:moderate','管理评价展示','REVIEW','隐藏或恢复商品评价','SYSTEM','SYSTEM'),
  (6703,'review:reply','回复商品评价','REVIEW','回复商品评价内容','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (6701,10002,'商品评价','REVIEW','reviews','/reviews','review:read',40,1,'SYSTEM','SYSTEM');

-- 仅首次补授评价权限时刷新超级管理员认证快照，重复执行不递增版本
UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (
  SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id
  WHERE r.code='SUPER_ADMIN' AND EXISTS (
    SELECT 1 FROM `shiwu_admin_permission` p WHERE p.code IN ('review:read','review:moderate','review:reply')
    AND NOT EXISTS (SELECT 1 FROM `shiwu_admin_role_permission` rp WHERE rp.role_id=r.id AND rp.permission_id=p.id)
  )
);

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 670000 + p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('review:read','review:moderate','review:reply')
WHERE r.code='SUPER_ADMIN';
