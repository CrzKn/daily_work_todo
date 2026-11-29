package com.daily_work_todo.schedule;

import com.daily_work_todo.service.PeriodicTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 周期任务定时生成：无需用户访问，每天自动补齐到期任务。
 * 生成逻辑按规则逐期抢占计划日期，重复执行不会产生重复任务。
 */
@Slf4j
@Component
public class PeriodicTaskScheduler {

    @Autowired
    private PeriodicTaskService periodicTaskService;

    /**
     * 每天 00:05 执行一次（可通过 periodic-task.generate-cron 覆盖）
     */
    @Scheduled(cron = "${periodic-task.generate-cron:0 5 0 * * ?}", zone = "Asia/Shanghai")
    public void generateDaily() {
        try {
            int generated = periodicTaskService.generateDueTasks();
            log.info("周期任务定时生成完成，共生成 {} 条任务", generated);
        } catch (Exception e) {
            log.error("周期任务定时生成失败", e);
        }
    }
}
