INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (110001,'search:read','查看搜索热词','SEARCH','查询搜索热门词与状态选项','SYSTEM','SYSTEM'),
  (110002,'search:write','维护搜索热词','SEARCH','新增编辑删除搜索热门词','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (110001,10003,'搜索热词','SEARCH','search-hot-keywords','/search-hot-keywords','search:read',30,1,'SYSTEM','SYSTEM');

-- 仅首次补授搜索权限时刷新超级管理员会话快照
UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (
  SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id
  WHERE r.code='SUPER_ADMIN' AND EXISTS (
    SELECT 1 FROM `shiwu_admin_permission` p WHERE p.code IN ('search:read','search:write')
    AND NOT EXISTS (SELECT 1 FROM `shiwu_admin_role_permission` rp WHERE rp.role_id=r.id AND rp.permission_id=p.id)
  )
);

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 11000000+p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('search:read','search:write') WHERE r.code='SUPER_ADMIN';

