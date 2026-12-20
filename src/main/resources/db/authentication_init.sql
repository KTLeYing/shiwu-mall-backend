-- 登录鉴权基础数据脚本，建表完成后手动执行，不包含账号密码

INSERT INTO `shiwu_admin_role` (
  `id`, `code`, `name`, `status`, `built_in`, `sort_order`, `create_by`, `update_by`
) VALUES
  (1, 'OPERATOR', '运营人员', 1, 1, 1, 'SYSTEM', 'SYSTEM'),
  (2, 'ADMIN', '普通管理员', 1, 1, 2, 'SYSTEM', 'SYSTEM'),
  (3, 'SUPER_ADMIN', '超级管理员', 1, 1, 3, 'SYSTEM', 'SYSTEM');

INSERT INTO `shiwu_admin_permission` (
  `id`, `code`, `name`, `module`, `description`, `create_by`, `update_by`
) VALUES
  (1, 'workbench:read', '查看工作台', 'WORKBENCH', '查看当前运营概况', 'SYSTEM', 'SYSTEM'),
  (2, 'admin:user:read', '查看管理员', 'ADMIN', '查询管理员账号', 'SYSTEM', 'SYSTEM'),
  (3, 'admin:user:status', '启停管理员', 'ADMIN', '修改管理员状态', 'SYSTEM', 'SYSTEM'),
  (4, 'admin:role:read', '查看角色权限', 'ADMIN', '查询角色权限列表', 'SYSTEM', 'SYSTEM');

INSERT INTO `shiwu_admin_role_permission` (
  `id`, `role_id`, `permission_id`, `create_by`, `update_by`
) VALUES
  (1, 1, 1, 'SYSTEM', 'SYSTEM'),
  (2, 2, 1, 'SYSTEM', 'SYSTEM'),
  (3, 2, 2, 'SYSTEM', 'SYSTEM'),
  (4, 3, 1, 'SYSTEM', 'SYSTEM'),
  (5, 3, 2, 'SYSTEM', 'SYSTEM'),
  (6, 3, 3, 'SYSTEM', 'SYSTEM'),
  (7, 3, 4, 'SYSTEM', 'SYSTEM');

INSERT INTO `shiwu_admin_menu` (
  `id`, `parent_id`, `name`, `module`, `route_name`, `route_path`, `permission_code`, `sort_order`, `status`, `create_by`, `update_by`
) VALUES
  (1, 0, '工作台', 'WORKBENCH', 'workbench', '/', 'workbench:read', 1, 1, 'SYSTEM', 'SYSTEM'),
  (10001, 0, '通用模块', 'ADMIN', 'common-group', '', '', 10, 1, 'SYSTEM', 'SYSTEM'),
  (2, 10001, '管理员账号', 'ADMIN', 'accounts', '/accounts', 'admin:user:read', 10, 1, 'SYSTEM', 'SYSTEM'),
  (3, 10001, '角色与权限', 'ADMIN', 'roles', '/roles', 'admin:role:read', 20, 1, 'SYSTEM', 'SYSTEM'),
  (10011, 10001, '权限编目', 'ADMIN', 'permissions', '/permissions', 'admin:role:read', 30, 1, 'SYSTEM', 'SYSTEM'),
  (10012, 10001, '菜单管理', 'ADMIN', 'menus', '/menus', 'admin:role:read', 40, 1, 'SYSTEM', 'SYSTEM'),
  (10013, 10001, '操作审计', 'ADMIN', 'audit', '/audit', 'admin:role:read', 50, 1, 'SYSTEM', 'SYSTEM');
