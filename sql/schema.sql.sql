-- ============================================================================
-- 个人任务管理数据库 建表脚本 (schema.sql)
-- 依据字段定义截图整理，共 4 张表：personal_task / tags / prioritys / pt_status
--
-- 适用版本：MySQL 8.0（最低 5.7.7+，且需 DYNAMIC 行格式）
--           原因：VARCHAR(255) + utf8mb4 的索引占 1020 字节，超出老版本
--           COMPACT 行格式的 767 字节上限；DATETIME 的 DEFAULT/ON UPDATE
--           CURRENT_TIMESTAMP 需 MySQL 5.6.5+。
-- 统一约定：InnoDB / utf8mb4 / utf8mb4_unicode_ci / 列与表均带 COMMENT
-- 执行顺序：先建 3 张字典表，再建主表 personal_task，最后按需启用外键。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 可选：重建脚本（会清空数据，默认注释掉）
-- 若已添加外键，必须先删子表，再删父表。
-- ----------------------------------------------------------------------------
-- DROP TABLE IF EXISTS `personal_task`;
-- DROP TABLE IF EXISTS `tags`;
-- DROP TABLE IF EXISTS `prioritys`;
-- DROP TABLE IF EXISTS `pt_status`;

-- ----------------------------------------------------------------------------
-- 1. 标签字典表
--    截图中 tag_id 约束为 "PK, UNIQUE"；主键天然唯一，故不重复建唯一索引。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `tags` (
  `tag_id`   VARCHAR(255) NOT NULL COMMENT '标签id',
  `tag_name` VARCHAR(255) NOT NULL COMMENT '标签名称',
  PRIMARY KEY (`tag_id`),
  UNIQUE KEY `uk_tags_tag_name` (`tag_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='标签表';

-- ----------------------------------------------------------------------------
-- 2. 优先级字典表
--    表名 prioritys 按截图原文保留（priority 的标准复数为 priorities）。
--    priority_order 无默认值、无唯一约束，插入时必须显式给值。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `prioritys` (
  `priority_id`    VARCHAR(255) NOT NULL COMMENT '优先级id',
  `priority_name`  VARCHAR(255) NOT NULL COMMENT '优先级名称',
  `priority_order` INT          NOT NULL COMMENT '排序字段',
  PRIMARY KEY (`priority_id`),
  UNIQUE KEY `uk_prioritys_name` (`priority_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='优先级表';

-- ----------------------------------------------------------------------------
-- 3. 任务状态字典表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pt_status` (
  `pt_status_id`    VARCHAR(255) NOT NULL COMMENT '任务状态id',
  `pt_status_name`  VARCHAR(255) NOT NULL COMMENT '任务状态名称',
  `pt_status_order` INT          NOT NULL COMMENT '排序字段',
  PRIMARY KEY (`pt_status_id`),
  UNIQUE KEY `uk_pt_status_name` (`pt_status_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='任务状态表';

-- ----------------------------------------------------------------------------
-- 4. 个人任务主表
--    字段名 created_tme 按截图原文保留（疑为 created_time 笔误，见下方修正段）。
--    updated_time 的 ON UPDATE 在截图中被截断，按 MySQL 标准补 CURRENT_TIMESTAMP。
--    tag_id / priority_id / pt_status_id 允许 NULL，表示任务可不带标签/优先级/状态。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `personal_task` (
  `pt_id`        VARCHAR(255) NOT NULL                                                        COMMENT '主键',
  `content`      TEXT         NOT NULL                                                        COMMENT '任务正文（纯文本）',
  `tag_id`       VARCHAR(255) NULL DEFAULT NULL                                              COMMENT '标签id',
  `created_tme`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP                            COMMENT '创建时间',
  `updated_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `priority_id`  VARCHAR(255) NULL DEFAULT NULL                                              COMMENT '优先级id',
  `pt_status_id` VARCHAR(255) NULL DEFAULT NULL                                              COMMENT '状态id',
  `deadline_time` DATETIME    NULL DEFAULT NULL                                              COMMENT '任务截止日期，可空',
  PRIMARY KEY (`pt_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='个人任务表';

-- ----------------------------------------------------------------------------
-- 可选 A：外键约束（截图中未要求，按业务需要取消注释后执行）
--   三个 *_id 允许 NULL，NULL 不参与外键检查。
--   添加外键时 MySQL 会自动在子表创建对应索引。
--   注意：重复执行会因同名外键已存在而报错，仅在首次初始化时执行一次。
-- ----------------------------------------------------------------------------
-- ALTER TABLE `personal_task`
--   ADD CONSTRAINT `fk_pt_tag`      FOREIGN KEY (`tag_id`)       REFERENCES `tags` (`tag_id`),
--   ADD CONSTRAINT `fk_pt_priority` FOREIGN KEY (`priority_id`)  REFERENCES `prioritys` (`priority_id`),
--   ADD CONSTRAINT `fk_pt_status`   FOREIGN KEY (`pt_status_id`) REFERENCES `pt_status` (`pt_status_id`);

-- ----------------------------------------------------------------------------
-- 可选 B：若不启用外键，但经常按标签/优先级/状态筛选，建议补普通索引
-- ----------------------------------------------------------------------------
-- CREATE INDEX `idx_pt_tag`      ON `personal_task` (`tag_id`);
-- CREATE INDEX `idx_pt_priority` ON `personal_task` (`priority_id`);
-- CREATE INDEX `idx_pt_status`   ON `personal_task` (`pt_status_id`);

-- ----------------------------------------------------------------------------
-- 可选 C：修正截图中的疑似拼写（需同步修改业务代码与 ORM 映射）
-- ----------------------------------------------------------------------------
-- ALTER TABLE `personal_task` CHANGE `created_tme` `created_time`
--   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间';
-- RENAME TABLE `prioritys` TO `priorities`;