package com.daily_work_todo.dto;

import lombok.Data;

/**
 * 单日统计数量，用于每日新增/完成趋势
 */
@Data
public class StatsDailyCount {

    /** 日期，格式 yyyy-MM-dd */
    private String date;

    /** 当日数量 */
    private long value;
}
