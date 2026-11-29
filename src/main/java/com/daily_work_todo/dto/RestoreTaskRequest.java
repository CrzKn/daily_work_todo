package com.daily_work_todo.dto;

import lombok.Data;

import java.util.List;

/**
 * 归档任务恢复请求：支持单条与批量恢复
 */
@Data
public class RestoreTaskRequest {

    /** 待恢复的任务id集合 */
    private List<String> ptIds;

    /** 恢复后的目标状态id */
    private String ptStatusId;
}
