package com.daily_work_todo.dto;

import lombok.Data;

import java.time.LocalDate;

/**
 * 单日统计数量，用于每日新增/完成趋势
 */
@Data
public class StatsDailyCount {

    /** 统计日期 */
    private LocalDate date;

    /** 当日数量 */
    private long value;
}
