-- 认证模块结构升级脚本，已有数据库执行一次

ALTER TABLE `shiwu_admin_menu`
  ADD COLUMN `module` varchar(32) DEFAULT '' COMMENT '所属业务模块编码' AFTER `name`;

ALTER TABLE `shiwu_admin_audit_log`
  ADD COLUMN `uri` varchar(256) DEFAULT '' COMMENT '请求路径' AFTER `request_id`;

UPDATE `shiwu_admin_permission`
SET `module` = UPPER(`module`);

UPDATE `shiwu_admin_menu`
SET `module` = UPPER(`module`);

UPDATE `shiwu_admin_audit_log`
SET `module` = UPPER(`module`);

UPDATE `shiwu_admin_audit_log`
SET `action` = 'UPDATE'
WHERE `action` NOT IN ('CREATE', 'UPDATE', 'DELETE')
   OR `action` IS NULL
   OR `action` = '';
