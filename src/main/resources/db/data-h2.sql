MERGE INTO pt_status (pt_status_id, pt_status_name, pt_status_order, is_history, delete_status)
KEY (pt_status_id) VALUES
    ('94d0750b83bf953619dfe7f4ffbd3428', '待规划', 0, 0, 0),
    ('status_todo', '待办', 1, 0, 0),
    ('status_doing', '进行中', 2, 0, 0),
    ('status_done', '已完成', 3, 1, 0),
    ('status_archived', '已归档', 4, 1, 0);

MERGE INTO prioritys (priority_id, priority_name, priority_order, delete_status)
KEY (priority_id) VALUES
    ('prio_urgent', '紧急', 1, 0),
    ('prio_high', '高', 2, 0),
    ('prio_medium', '中', 3, 0),
    ('prio_low', '低', 4, 0);
