INSERT IGNORE INTO `shiwu_admin_permission` (`id`,`code`,`name`,`module`,`description`,`create_by`,`update_by`) VALUES
  (5001,'product:read','查看商品','PRODUCT','查询商品和分类','SYSTEM','SYSTEM'),
  (5002,'product:write','维护商品','PRODUCT','编辑商品、上下架和上传图片','SYSTEM','SYSTEM'),
  (5003,'product:category','管理商品分类','PRODUCT','新增、编辑和删除分类','SYSTEM','SYSTEM'),
  (5004,'product:home','管理首页运营','PRODUCT','维护轮播图与推荐商品','SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_menu` (`id`,`parent_id`,`name`,`module`,`route_name`,`route_path`,`permission_code`,`sort_order`,`status`,`create_by`,`update_by`) VALUES
  (10002,0,'商品模块','PRODUCT','product-group','','',20,1,'SYSTEM','SYSTEM'),
  (10003,0,'运营模块','OPERATIONS','operations-group','','',30,1,'SYSTEM','SYSTEM'),
  (5001,10002,'商品管理','PRODUCT','products','/products','product:read',10,1,'SYSTEM','SYSTEM'),
  (5002,10002,'商品分类','PRODUCT','categories','/categories','product:category',20,1,'SYSTEM','SYSTEM'),
  (5003,10003,'首页运营','OPERATIONS','banners','/banners','product:home',10,1,'SYSTEM','SYSTEM');

INSERT IGNORE INTO `shiwu_admin_role_permission` (`id`,`role_id`,`permission_id`,`create_by`,`update_by`)
SELECT 500000 + p.id,r.id,p.id,'SYSTEM','SYSTEM' FROM `shiwu_admin_role` r
JOIN `shiwu_admin_permission` p ON p.code IN ('product:read','product:write','product:category','product:home')
WHERE r.code='SUPER_ADMIN';

UPDATE `shiwu_admin_user` SET `auth_version`=COALESCE(`auth_version`,0)+1,`update_time`=CURRENT_TIMESTAMP,`update_by`='SYSTEM'
WHERE `id` IN (SELECT ur.user_id FROM `shiwu_admin_user_role` ur JOIN `shiwu_admin_role` r ON r.id=ur.role_id WHERE r.code='SUPER_ADMIN');
