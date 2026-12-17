INSERT INTO admin_role(id,code,name,sort_order) VALUES (1,'OPERATOR','运营人员',1),(2,'ADMIN','普通管理员',2),(3,'SUPER_ADMIN','超级管理员',3);
INSERT INTO admin_permission(id,code,name,module,description) VALUES
(1,'workbench:read','查看工作台','workbench','查看当前运营概况'),
(2,'admin:user:read','查看管理员','admin','查询管理员账号'),
(3,'admin:user:status','启停管理员','admin','修改管理员状态'),
(4,'admin:role:read','查看角色权限','admin','查询角色权限列表');
INSERT INTO admin_role_permission(id,role_id,permission_id) VALUES (1,1,1),(2,2,1),(3,2,2),(4,3,1),(5,3,2),(6,3,3),(7,3,4);
INSERT INTO admin_menu(id,name,route_name,route_path,permission_code,sort_order) VALUES
(1,'工作台','workbench','/','workbench:read',1),
(2,'管理员','accounts','/accounts','admin:user:read',2),
(3,'角色权限','roles','/roles','admin:role:read',3);
