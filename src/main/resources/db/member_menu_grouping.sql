-- 已有环境会员菜单分组升级，在 operations_init.sql 初始化后手动执行
-- 可重复执行，保留会员页面的 ID、路由、权限编码和自定义名称

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`)
VALUES (10005,0,'会员模块','MEMBER','member-group','','',50,1,'SYSTEM','SYSTEM');

UPDATE `shiwu_admin_menu`
SET `parent_id`=(SELECT `id` FROM (SELECT `id` FROM `shiwu_admin_menu` WHERE `route_name`='member-group') AS member_directory),
    `module`='MEMBER',`sort_order`=10,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `route_name`='members'
  AND (`parent_id` IS NULL OR `parent_id`<>(SELECT `id` FROM (SELECT `id` FROM `shiwu_admin_menu` WHERE `route_name`='member-group') AS member_directory)
       OR `module` IS NULL OR `module`<>'MEMBER' OR `sort_order` IS NULL OR `sort_order`<>10);
