-- 联系资料升级，可重复执行，历史资料保留空值

SET @member_contact_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='email')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `email` varchar(256) DEFAULT NULL COMMENT ''通知邮箱''', 'SELECT 1');
PREPARE member_contact_statement FROM @member_contact_ddl;
EXECUTE member_contact_statement;
DEALLOCATE PREPARE member_contact_statement;

SET @member_contact_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='phone')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `phone` varchar(32) DEFAULT NULL COMMENT ''大陆手机号''', 'SELECT 1');
PREPARE member_contact_statement FROM @member_contact_ddl;
EXECUTE member_contact_statement;
DEALLOCATE PREPARE member_contact_statement;

SET @member_contact_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='gender')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `gender` varchar(16) DEFAULT NULL COMMENT ''性别，MALE男 FEMALE女 UNDISCLOSED保密''', 'SELECT 1');
PREPARE member_contact_statement FROM @member_contact_ddl;
EXECUTE member_contact_statement;
DEALLOCATE PREPARE member_contact_statement;

SET @member_contact_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='birthday')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `birthday` date DEFAULT NULL COMMENT ''会员生日''', 'SELECT 1');
PREPARE member_contact_statement FROM @member_contact_ddl;
EXECUTE member_contact_statement;
DEALLOCATE PREPARE member_contact_statement;

SET @member_contact_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='email_notification_enabled')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `email_notification_enabled` tinyint DEFAULT 1 COMMENT ''邮件通知开关，1开启0关闭''', 'SELECT 1');
PREPARE member_contact_statement FROM @member_contact_ddl;
EXECUTE member_contact_statement;
DEALLOCATE PREPARE member_contact_statement;

SET @member_contact_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='contact_version')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `contact_version` int DEFAULT 0 COMMENT ''联系资料并发版本''', 'SELECT 1');
PREPARE member_contact_statement FROM @member_contact_ddl;
EXECUTE member_contact_statement;
DEALLOCATE PREPARE member_contact_statement;
