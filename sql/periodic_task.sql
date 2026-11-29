-- ============================================================
-- 周期任务规则表
-- 说明：周期规则是任务模板，系统按计划日期生成 personal_task 中的任务实例
-- 数据库：daily_work_todo（MySQL）
-- ============================================================

CREATE TABLE IF NOT EXISTS `periodic_task`
(
    `periodic_task_id`     VARCHAR(32)      NOT NULL COMMENT '周期任务规则ID，UUID',
    `title`                VARCHAR(200)     NOT NULL COMMENT '任务标题，生成任务时使用',
    `content`              TEXT             NOT NULL COMMENT '任务内容，生成任务时使用',
    `tag_id`               VARCHAR(32)      DEFAULT NULL COMMENT '关联标签ID，可空',
    `priority_id`          VARCHAR(32)      DEFAULT NULL COMMENT '关联优先级ID，可空',
    `cycle_type`           VARCHAR(10)      NOT NULL COMMENT '周期类型：DAILY-每日，WEEKLY-每周，MONTHLY-每月',
    `weekly_day`           TINYINT UNSIGNED DEFAULT NULL COMMENT '每周执行日：1=周一 ... 7=周日，cycle_type=WEEKLY 时必填',
    `monthly_day`          TINYINT UNSIGNED DEFAULT NULL COMMENT '每月执行日：1-31，cycle_type=MONTHLY 时必填；当月无该日期时跳过',
    `start_date`           DATE             NOT NULL COMMENT '开始日期，规则最早生效的自然日',
    `enable_status`        TINYINT          NOT NULL DEFAULT 1 COMMENT '启用状态：1-启用，0-停用',
    `last_generate_date`   DATE             DEFAULT NULL COMMENT '最近一次成功生成的计划日期，用于防止同一期重复生成',
    `last_generate_task_id` VARCHAR(32)     DEFAULT NULL COMMENT '最近一次生成的任务ID，用于来源追溯',
    `last_fail_date`       DATE             DEFAULT NULL COMMENT '最近一次生成失败的计划日期，用于失败重试提示',
    `delete_status`        TINYINT          NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `created_time`         DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_time`         DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`periodic_task_id`),
    KEY `idx_enable_last_generate` (`delete_status`, `enable_status`, `last_generate_date`),
    KEY `idx_start_date` (`start_date`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='周期任务规则表';
