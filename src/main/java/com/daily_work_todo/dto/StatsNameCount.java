package com.daily_work_todo.dto;

import lombok.Data;

/**
 * 统计结果中的「名称 → 数量」条目，用于状态分布与标签分布
 */
@Data
public class StatsNameCount {

    /** 名称（状态名、标签名或「未分类」） */
    private String name;

    /** 数量 */
    private long value;
}
