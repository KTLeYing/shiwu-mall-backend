-- 已有环境仅迁移商品模块下的首页专题和搜索热词，保留自定义目录、路由和权限
-- 仅在标准运营目录存在时执行，重复运行不更新已迁移的记录
UPDATE `shiwu_admin_menu`
SET `parent_id` = 10003,
    `sort_order` = CASE `route_name` WHEN 'topics' THEN 20 WHEN 'search-hot-keywords' THEN 30 END,
    `update_time` = CURRENT_TIMESTAMP,
    `update_by` = 'SYSTEM'
WHERE `parent_id` = 10002
  AND `route_name` IN ('topics', 'search-hot-keywords')
  AND EXISTS (
    SELECT 1 FROM (
      SELECT `id` FROM `shiwu_admin_menu`
      WHERE `id` = 10003 AND `route_name` = 'operations-group' AND `route_path` = ''
      LIMIT 1
    ) AS operations_directory
  );
