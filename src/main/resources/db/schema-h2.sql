CREATE TABLE IF NOT EXISTS tags (
    tag_id VARCHAR(255) NOT NULL,
    tag_name VARCHAR(255) NOT NULL,
    delete_status INT NOT NULL DEFAULT 0,
    PRIMARY KEY (tag_id),
    CONSTRAINT uk_tags_tag_name UNIQUE (tag_name)
);

CREATE TABLE IF NOT EXISTS prioritys (
    priority_id VARCHAR(255) NOT NULL,
    priority_name VARCHAR(255) NOT NULL,
    priority_order INT NOT NULL,
    delete_status INT NOT NULL DEFAULT 0,
    PRIMARY KEY (priority_id),
    CONSTRAINT uk_prioritys_name UNIQUE (priority_name)
);

CREATE TABLE IF NOT EXISTS pt_status (
    pt_status_id VARCHAR(255) NOT NULL,
    pt_status_name VARCHAR(255) NOT NULL,
    pt_status_order INT NOT NULL,
    is_history TINYINT NOT NULL DEFAULT 0,
    delete_status INT NOT NULL DEFAULT 0,
    PRIMARY KEY (pt_status_id),
    CONSTRAINT uk_pt_status_name UNIQUE (pt_status_name)
);

CREATE TABLE IF NOT EXISTS personal_task (
    pt_id VARCHAR(255) NOT NULL,
    title VARCHAR(255) DEFAULT NULL,
    content TEXT DEFAULT NULL,
    tag_id VARCHAR(255) DEFAULT NULL,
    created_tme DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    priority_id VARCHAR(255) DEFAULT NULL,
    pt_status_id VARCHAR(255) DEFAULT NULL,
    deadline_time DATETIME DEFAULT NULL,
    archived_time DATETIME DEFAULT NULL,
    sort_order INT DEFAULT NULL,
    PRIMARY KEY (pt_id)
);

CREATE INDEX IF NOT EXISTS idx_pt_status ON personal_task (pt_status_id);
CREATE INDEX IF NOT EXISTS idx_pt_deadline ON personal_task (deadline_time);

CREATE TABLE IF NOT EXISTS periodic_task (
    periodic_task_id VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content TEXT NOT NULL,
    tag_id VARCHAR(32) DEFAULT NULL,
    priority_id VARCHAR(32) DEFAULT NULL,
    cycle_type VARCHAR(10) NOT NULL,
    weekly_day TINYINT DEFAULT NULL,
    monthly_day TINYINT DEFAULT NULL,
    cron_expression VARCHAR(100) DEFAULT NULL,
    start_date DATE NOT NULL,
    enable_status TINYINT NOT NULL DEFAULT 1,
    last_generate_date DATE DEFAULT NULL,
    last_generate_task_id VARCHAR(32) DEFAULT NULL,
    last_fail_date DATE DEFAULT NULL,
    delete_status TINYINT NOT NULL DEFAULT 0,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (periodic_task_id)
);

CREATE INDEX IF NOT EXISTS idx_enable_last_generate
    ON periodic_task (delete_status, enable_status, last_generate_date);
CREATE INDEX IF NOT EXISTS idx_start_date ON periodic_task (start_date);

CREATE TABLE IF NOT EXISTS notification (
    notification_id VARCHAR(32) NOT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content VARCHAR(500) NOT NULL,
    biz_key VARCHAR(200) DEFAULT NULL,
    read_status TINYINT NOT NULL DEFAULT 0,
    read_time DATETIME DEFAULT NULL,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notification_id),
    CONSTRAINT uk_notification_biz_key UNIQUE (biz_key)
);

CREATE INDEX IF NOT EXISTS idx_read_created ON notification (read_status, created_time);

CREATE TABLE IF NOT EXISTS periodic_task_generation (
    generation_id VARCHAR(32) NOT NULL,
    periodic_task_id VARCHAR(32) NOT NULL,
    plan_date DATE NOT NULL,
    task_id VARCHAR(32) DEFAULT NULL,
    status VARCHAR(16) NOT NULL,
    fail_reason VARCHAR(255) DEFAULT NULL,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (generation_id),
    CONSTRAINT uk_generation_rule_date UNIQUE (periodic_task_id, plan_date)
);

CREATE INDEX IF NOT EXISTS idx_generation_status
    ON periodic_task_generation (periodic_task_id, status);
