package com.daily_work_todo.service;

import com.daily_work_todo.dto.StatsOverview;

import java.time.LocalDate;

/**
 * 统计与仪表盘服务
 */
public interface StatsService {

    /**
     * 查询统计总览。时间范围为空时默认近 7 天（含今天）。
     */
    StatsOverview overview(LocalDate startDate, LocalDate endDate);
}
