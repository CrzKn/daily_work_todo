package com.daily_work_todo.dto;

import lombok.Data;

import java.util.List;

/**
 * 批量操作任务请求
 */
@Data
public class BatchTaskRequest {

    /** 待操作的任务id集合 */
    private List<String> ptIds;

    /**
     * 目标状态id（批量改状态时使用）
     */
    private String ptStatusId;

    /**
     * 目标优先级id（批量改优先级时使用）
     */
    private String priorityId;

    /**
     * 目标标签id（批量改标签时使用）
     */
    private String tagId;

    /**
     * 标签操作模式：
     * - replace：整体替换标签
     * - append：追加标签（避免重复）
     * - remove：移除指定标签
     */
    private String tagMode;
}
