package com.daily_work_todo.controller;

import com.daily_work_todo.dto.StatsOverview;
import com.daily_work_todo.service.StatsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 统计与仪表盘控制层
 */
@RestController
@RequestMapping("/stats")
public class StatsController {

    @Autowired
    private StatsService statsService;

    /**
     * 统计总览：KPI、状态分布、每日趋势、标签分布、周期规则成功率。
     * 时间范围为空时默认近 7 天（含今天）。
     */
    @GetMapping("/overview")
    public StatsOverview overview(
            @RequestParam(value = "startDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(value = "endDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return statsService.overview(startDate, endDate);
    }
}
