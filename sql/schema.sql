-- ============================================================================
-- Daily Work Todo 完整数据库初始化脚本
-- 适用：MySQL 8.0
-- 字符集：utf8mb4
--
-- 用途：
--   1. 创建数据库 daily_work_todo（如不存在）；
--   2. 创建当前代码使用的 6 张表；
--   3. 初始化任务状态与优先级。
--
-- 说明：
--   - 本脚本不会删除数据库或数据表，也不会清空任务。
--   - 初始字典使用“不存在才插入”，重复执行不会覆盖已有配置。
--   - 本脚本已包含全部历史增量列（is_history / archived_time /
--     deadline_time / sort_order / cron_expression），新库一次执行到位。
-- ============================================================================

CREATE DATABASE IF NOT EXISTS `daily_work_todo`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE `daily_work_todo`;

-- ----------------------------------------------------------------------------
-- 1. 标签字典表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `tags` (
  `tag_id`        VARCHAR(255) NOT NULL COMMENT '标签ID',
  `tag_name`      VARCHAR(255) NOT NULL COMMENT '标签名称',
  `delete_status` INT          NOT NULL DEFAULT 0 COMMENT '软删除标记：0未删除，1已删除',
  PRIMARY KEY (`tag_id`),
  UNIQUE KEY `uk_tags_tag_name` (`tag_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='标签表';

-- ----------------------------------------------------------------------------
-- 2. 优先级字典表
--    表名 prioritys 为项目现有名称，不改为 priorities。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `prioritys` (
  `priority_id`    VARCHAR(255) NOT NULL COMMENT '优先级ID',
  `priority_name`  VARCHAR(255) NOT NULL COMMENT '优先级名称',
  `priority_order` INT          NOT NULL COMMENT '排序值，越小越靠前',
  `delete_status`  INT          NOT NULL DEFAULT 0 COMMENT '软删除标记：0未删除，1已删除',
  PRIMARY KEY (`priority_id`),
  UNIQUE KEY `uk_prioritys_name` (`priority_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='优先级表';

-- ----------------------------------------------------------------------------
-- 3. 任务状态字典表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pt_status` (
  `pt_status_id`    VARCHAR(255) NOT NULL COMMENT '任务状态ID',
  `pt_status_name`  VARCHAR(255) NOT NULL COMMENT '任务状态名称',
  `pt_status_order` INT          NOT NULL COMMENT '排序值，越小越靠前，决定看板列顺序',
  `is_history`      TINYINT      NOT NULL DEFAULT 0 COMMENT '是否计入历史：1是，0否',
  `delete_status`   INT          NOT NULL DEFAULT 0 COMMENT '软删除标记：0未删除，1已删除',
  PRIMARY KEY (`pt_status_id`),
  UNIQUE KEY `uk_pt_status_name` (`pt_status_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='任务状态表';

-- ----------------------------------------------------------------------------
-- 4. 个人任务表
--    created_tme 为项目现有字段名，不是笔误修正后的 created_time。
--    tag_id 可保存多个以英文逗号分隔的标签ID。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `personal_task` (
  `pt_id`          VARCHAR(255) NOT NULL COMMENT '任务ID',
  `title`          VARCHAR(255) NULL DEFAULT NULL COMMENT '任务标题',
  `content`        TEXT         NULL COMMENT '任务正文（纯文本）',
  `tag_id`         VARCHAR(255) NULL DEFAULT NULL COMMENT '标签ID，多个以英文逗号分隔',
  `created_tme`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_time`   DATETIME     NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `priority_id`    VARCHAR(255) NULL DEFAULT NULL COMMENT '优先级ID',
  `pt_status_id`   VARCHAR(255) NULL DEFAULT NULL COMMENT '任务状态ID',
  `deadline_time`  DATETIME     NULL DEFAULT NULL COMMENT '截止时间',
  `archived_time`  DATETIME     NULL DEFAULT NULL COMMENT '进入历史状态的时间；离开历史状态时清空',
  `sort_order`     INT          NULL DEFAULT NULL COMMENT '列内手动排序值，越小越靠前；NULL表示未手动排序',
  PRIMARY KEY (`pt_id`),
  KEY `idx_pt_status` (`pt_status_id`),
  KEY `idx_pt_deadline` (`deadline_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='个人任务表';

-- ----------------------------------------------------------------------------
-- 5. 周期任务规则表
--    周期规则是任务模板，生成后的任务实例保存在 personal_task。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `periodic_task` (
  `periodic_task_id`      VARCHAR(32)      NOT NULL COMMENT '周期规则ID',
  `title`                 VARCHAR(200)     NOT NULL COMMENT '任务标题',
  `content`               TEXT             NOT NULL COMMENT '任务内容',
  `tag_id`                VARCHAR(32)      DEFAULT NULL COMMENT '标签ID，可空',
  `priority_id`           VARCHAR(32)      DEFAULT NULL COMMENT '优先级ID，可空',
  `cycle_type`            VARCHAR(10)      NOT NULL COMMENT '周期类型：DAILY/WEEKLY/MONTHLY/CRON',
  `weekly_day`            TINYINT UNSIGNED DEFAULT NULL COMMENT '每周执行日：1周一至7周日',
  `monthly_day`           TINYINT UNSIGNED DEFAULT NULL COMMENT '每月执行日：1至31；当月无该日期则跳过',
  `cron_expression`       VARCHAR(100)     DEFAULT NULL COMMENT 'cron 表达式：cycle_type=CRON 时必填，5 位或 6 位',
  `start_date`            DATE             NOT NULL COMMENT '规则开始日期',
  `enable_status`         TINYINT          NOT NULL DEFAULT 1 COMMENT '启用状态：1启用，0停用',
  `last_generate_date`    DATE             DEFAULT NULL COMMENT '最近一次成功生成的计划日期',
  `last_generate_task_id` VARCHAR(32)      DEFAULT NULL COMMENT '最近一次生成的任务ID',
  `last_fail_date`        DATE             DEFAULT NULL COMMENT '最近一次生成失败的计划日期',
  `delete_status`         TINYINT          NOT NULL DEFAULT 0 COMMENT '软删除标记：0未删除，1已删除',
  `created_time`          DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_time`          DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`periodic_task_id`),
  KEY `idx_enable_last_generate` (`delete_status`, `enable_status`, `last_generate_date`),
  KEY `idx_start_date` (`start_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='周期任务规则表';

-- ----------------------------------------------------------------------------
-- 6. 站内通知表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `notification` (
  `notification_id` VARCHAR(32)  NOT NULL COMMENT '通知ID',
  `type`            VARCHAR(32)  NOT NULL COMMENT '通知类型',
  `title`           VARCHAR(200) NOT NULL COMMENT '通知标题',
  `content`         VARCHAR(500) NOT NULL COMMENT '通知正文',
  `biz_key`         VARCHAR(200) DEFAULT NULL COMMENT '业务去重键',
  `read_status`     TINYINT      NOT NULL DEFAULT 0 COMMENT '已读状态：0未读，1已读',
  `read_time`       DATETIME     DEFAULT NULL COMMENT '已读时间',
  `created_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`notification_id`),
  UNIQUE KEY `uk_notification_biz_key` (`biz_key`),
  KEY `idx_read_created` (`read_status`, `created_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='站内通知表';

-- ----------------------------------------------------------------------------
-- 7. 周期任务生成台账表
--    每条「规则 + 计划日期」至多一条，用于周期生成的幂等兜底与历史缺口追溯。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `periodic_task_generation` (
  `generation_id`    VARCHAR(32)  NOT NULL COMMENT '台账ID',
  `periodic_task_id` VARCHAR(32)  NOT NULL COMMENT '周期规则ID',
  `plan_date`        DATE         NOT NULL COMMENT '计划日期',
  `task_id`          VARCHAR(32)  DEFAULT NULL COMMENT '生成的任务ID，处理中/失败为空',
  `status`           VARCHAR(16)  NOT NULL COMMENT '状态：SUCCESS成功、FAIL失败、GENERATING处理中',
  `fail_reason`      VARCHAR(255) DEFAULT NULL COMMENT '失败原因（截断）',
  `created_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`generation_id`),
  UNIQUE KEY `uk_generation_rule_date` (`periodic_task_id`, `plan_date`),
  KEY `idx_generation_status` (`periodic_task_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='周期任务生成台账表';

-- ----------------------------------------------------------------------------
-- 初始任务状态
-- 同时按 ID 和名称判断，任一项已存在则跳过，避免覆盖用户修改。
-- “待规划”来自当前开发库的现有配置，不属于后端固定依赖；如不需要，
-- 可不执行下面第一条 INSERT，或在初始化后通过设置页面删除。
-- status_todo / status_done / status_archived 被后端固定逻辑引用，
-- 如无必要请勿修改这些ID。
-- ----------------------------------------------------------------------------
INSERT INTO `pt_status`
  (`pt_status_id`, `pt_status_name`, `pt_status_order`, `is_history`, `delete_status`)
SELECT '94d0750b83bf953619dfe7f4ffbd3428', '待规划', 0, 0, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `pt_status`
  WHERE `pt_status_id` = '94d0750b83bf953619dfe7f4ffbd3428'
     OR `pt_status_name` = '待规划'
);

INSERT INTO `pt_status`
  (`pt_status_id`, `pt_status_name`, `pt_status_order`, `is_history`, `delete_status`)
SELECT 'status_todo', '待办', 1, 0, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `pt_status`
  WHERE `pt_status_id` = 'status_todo' OR `pt_status_name` = '待办'
);

INSERT INTO `pt_status`
  (`pt_status_id`, `pt_status_name`, `pt_status_order`, `is_history`, `delete_status`)
SELECT 'status_doing', '进行中', 2, 0, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `pt_status`
  WHERE `pt_status_id` = 'status_doing' OR `pt_status_name` = '进行中'
);

INSERT INTO `pt_status`
  (`pt_status_id`, `pt_status_name`, `pt_status_order`, `is_history`, `delete_status`)
SELECT 'status_done', '已完成', 3, 1, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `pt_status`
  WHERE `pt_status_id` = 'status_done' OR `pt_status_name` = '已完成'
);

INSERT INTO `pt_status`
  (`pt_status_id`, `pt_status_name`, `pt_status_order`, `is_history`, `delete_status`)
SELECT 'status_archived', '已归档', 4, 1, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `pt_status`
  WHERE `pt_status_id` = 'status_archived' OR `pt_status_name` = '已归档'
);

-- ----------------------------------------------------------------------------
-- 初始优先级
-- ----------------------------------------------------------------------------
INSERT INTO `prioritys`
  (`priority_id`, `priority_name`, `priority_order`, `delete_status`)
SELECT 'prio_urgent', '紧急', 1, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `prioritys`
  WHERE `priority_id` = 'prio_urgent' OR `priority_name` = '紧急'
);

INSERT INTO `prioritys`
  (`priority_id`, `priority_name`, `priority_order`, `delete_status`)
SELECT 'prio_high', '高', 2, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `prioritys`
  WHERE `priority_id` = 'prio_high' OR `priority_name` = '高'
);

INSERT INTO `prioritys`
  (`priority_id`, `priority_name`, `priority_order`, `delete_status`)
SELECT 'prio_medium', '中', 3, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `prioritys`
  WHERE `priority_id` = 'prio_medium' OR `priority_name` = '中'
);

INSERT INTO `prioritys`
  (`priority_id`, `priority_name`, `priority_order`, `delete_status`)
SELECT 'prio_low', '低', 4, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `prioritys`
  WHERE `priority_id` = 'prio_low' OR `priority_name` = '低'
);

-- ----------------------------------------------------------------------------
-- 增量索引：截止提醒扫描按 deadline_time 范围过滤
-- 新库已在建表语句中包含 idx_pt_deadline，这里为已存在的库幂等补建
-- ----------------------------------------------------------------------------
SET @idx_pt_deadline_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'personal_task'
    AND INDEX_NAME = 'idx_pt_deadline'
);
SET @ddl_pt_deadline := IF(@idx_pt_deadline_exists = 0,
  'ALTER TABLE `personal_task` ADD INDEX `idx_pt_deadline` (`deadline_time`)',
  'SELECT 1');
PREPARE stmt_pt_deadline FROM @ddl_pt_deadline;
EXECUTE stmt_pt_deadline;
DEALLOCATE PREPARE stmt_pt_deadline;

