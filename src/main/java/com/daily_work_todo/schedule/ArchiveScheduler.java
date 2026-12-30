package com.daily_work_todo.schedule;

import com.daily_work_todo.service.AutoArchiveCoordinator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 自动归档定时任务：往日已完成的任务无需用户访问即可按时转入「已归档」，
 * 读接口只保留节流后的兜底触发，避免首屏请求承担跨天后的全部补归档写放大。
 */
@Slf4j
@Component
public class ArchiveScheduler {

    @Autowired
    private AutoArchiveCoordinator autoArchiveCoordinator;

    /**
     * 每天 00:10 执行一次（可通过 auto-archive.cron 覆盖），避开 00:05 周期任务生成与 00:30 通知清理
     */
    @Scheduled(cron = "${auto-archive.cron:0 10 0 * * ?}", zone = "Asia/Shanghai")
    public void archiveDaily() {
        autoArchiveCoordinator.archiveNow();
    }

    /**
     * 应用启动完成后补跑一次，覆盖桌面版整夜未打开的跨天场景
     */
    @EventListener(ApplicationReadyEvent.class)
    public void archiveOnStartup() {
        archiveDaily();
    }
}
