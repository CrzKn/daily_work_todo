-- ============================================================================
-- 任务截止日期模块 - 数据库变更脚本
-- 依据 requirement/requirement.md 7.2 R-02
-- 适用：MySQL 8.0
-- 变更内容：personal_task 新增 deadline_time
-- 幂等说明：使用 INFORMATION_SCHEMA 判断列是否存在，可重复执行。
-- ============================================================================

SET @col_exists = (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'personal_task'
    AND COLUMN_NAME = 'deadline_time'
);
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `personal_task` ADD COLUMN `deadline_time` DATETIME NULL DEFAULT NULL COMMENT ''任务截止日期，可空''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
