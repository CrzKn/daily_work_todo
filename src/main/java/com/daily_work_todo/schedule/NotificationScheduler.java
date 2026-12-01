package com.daily_work_todo.schedule;

import com.daily_work_todo.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 截止日期提醒扫描：定时检查临近截止与已逾期的任务并生成站内通知。
 * 扫描按业务键去重，重复执行不会产生重复通知。
 */
@Slf4j
@Component
public class NotificationScheduler {

    @Autowired
    private NotificationService notificationService;

    /**
     * 每 10 分钟扫描一次（可通过 notification.scan-cron 覆盖）
     */
    @Scheduled(cron = "${notification.scan-cron:0 */10 * * * ?}", zone = "Asia/Shanghai")
    public void scanDeadlines() {
        try {
            int created = notificationService.scanDeadlineNotifications();
            if (created > 0) {
                log.info("截止日期提醒扫描完成，新增 {} 条通知", created);
            }
        } catch (Exception e) {
            log.error("截止日期提醒扫描失败", e);
        }
    }

    /**
     * 应用启动完成后立即扫描一次，避免等到下一个扫描周期
     */
    @EventListener(ApplicationReadyEvent.class)
    public void scanOnStartup() {
        scanDeadlines();
    }
}
