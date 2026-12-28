INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (120001,'operations:topic:read','查看首页专题','OPERATIONS','查询首页专题与状态选项','SYSTEM','SYSTEM'),
  (120002,'operations:topic:write','维护首页专题','OPERATIONS','新增编辑删除首页专题','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (120001,10002,'首页专题','OPERATIONS','topics','/topics','operations:topic:read',50,1,'SYSTEM','SYSTEM');

-- 仅首次补授专题权限时刷新超级管理员会话快照
UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (
  SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id
  WHERE r.code='SUPER_ADMIN' AND EXISTS (
    SELECT 1 FROM `shiwu_admin_permission` p WHERE p.code IN ('operations:topic:read','operations:topic:write')
    AND NOT EXISTS (SELECT 1 FROM `shiwu_admin_role_permission` rp WHERE rp.role_id=r.id AND rp.permission_id=p.id)
  )
);

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 12000000+p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('operations:topic:read','operations:topic:write') WHERE r.code='SUPER_ADMIN';

