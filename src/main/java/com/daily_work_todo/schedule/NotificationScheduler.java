package com.daily_work_todo.schedule;

import com.daily_work_todo.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 站内通知维护：定时扫描临近截止与已逾期任务生成提醒，并按保留期清理历史通知。
 * 扫描按业务键去重，重复执行不会产生重复通知。
 */
@Slf4j
@Component
public class NotificationScheduler {

    @Autowired
    private NotificationService notificationService;

    /** 已读通知保留天数（notification.read-retain-days 可覆盖） */
    @Value("${notification.read-retain-days:30}")
    private int readRetainDays;

    /** 未读通知保留天数（notification.unread-retain-days 可覆盖） */
    @Value("${notification.unread-retain-days:90}")
    private int unreadRetainDays;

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
     * 每天凌晨清理一次过期通知（可通过 notification.cleanup-cron 覆盖），避开 00:05 的周期任务生成
     */
    @Scheduled(cron = "${notification.cleanup-cron:0 30 0 * * ?}", zone = "Asia/Shanghai")
    public void cleanupExpiredNotifications() {
        try {
            int deleted = notificationService.cleanupExpired(readRetainDays, unreadRetainDays);
            if (deleted > 0) {
                log.info("通知清理完成，删除 {} 条（已读保留 {} 天、未读保留 {} 天）",
                        deleted, readRetainDays, unreadRetainDays);
            }
        } catch (Exception e) {
            log.error("通知清理失败", e);
        }
    }

    /**
     * 应用启动完成后立即扫描一次并清理一次，避免等到下一个周期
     */
    @EventListener(ApplicationReadyEvent.class)
    public void scanOnStartup() {
        scanDeadlines();
        cleanupExpiredNotifications();
    }
}
