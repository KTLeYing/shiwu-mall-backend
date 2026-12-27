-- 会员资料升级脚本，可重复执行，执行前按部署流程备份数据库

SET @member_profile_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='member_no')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `member_no` varchar(32) DEFAULT NULL COMMENT ''不可变随机会员展示编号''', 'SELECT 1');
PREPARE member_profile_statement FROM @member_profile_ddl;
EXECUTE member_profile_statement;
DEALLOCATE PREPARE member_profile_statement;

SET @member_profile_ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND COLUMN_NAME='profile_version')=0,
  'ALTER TABLE `shiwu_member_user` ADD COLUMN `profile_version` int DEFAULT 0 COMMENT ''资料并发版本''', 'SELECT 1');
PREPARE member_profile_statement FROM @member_profile_ddl;
EXECUTE member_profile_statement;
DEALLOCATE PREPARE member_profile_statement;

UPDATE `shiwu_member_user`
SET `member_no`=CONCAT('SW',HEX(RANDOM_BYTES(8))), `update_time`=CURRENT_TIMESTAMP, `update_by`='SYSTEM'
WHERE `member_no` IS NULL OR `member_no`='';

SET @member_profile_ddl = IF((SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='shiwu_member_user' AND INDEX_NAME='uk_member_no')=0,
  'ALTER TABLE `shiwu_member_user` ADD UNIQUE KEY `uk_member_no` (`member_no`)', 'SELECT 1');
PREPARE member_profile_statement FROM @member_profile_ddl;
EXECUTE member_profile_statement;
DEALLOCATE PREPARE member_profile_statement;

CREATE TABLE IF NOT EXISTS `shiwu_member_avatar` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `member_id` bigint DEFAULT NULL COMMENT '会员ID',
  `content_type` varchar(32) DEFAULT '' COMMENT '真实图片类型',
  `content` mediumblob DEFAULT NULL COMMENT '安全重编码后的当前头像内容',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_id` (`member_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-会员模块-会员头像表';
