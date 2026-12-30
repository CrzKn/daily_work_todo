package com.daily_work_todo.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 自动归档协调器：把「任务归档」与「截止类通知清理」编排在一起，
 * 并给读接口提供进程内节流，避免看板多列并发请求重复全量扫描。
 * 通知清理放在本类而非 PersonalTaskServiceImpl，是为了避免与 NotificationServiceImpl 形成循环依赖。
 */
@Slf4j
@Component
public class AutoArchiveCoordinator {

    /** 上次真正执行归档的时间戳，0 表示本进程尚未执行过 */
    private final AtomicLong lastArchiveAt = new AtomicLong(0L);

    /** 读接口触发归档的最小间隔（秒），可用 auto-archive.throttle-seconds 覆盖 */
    @Value("${auto-archive.throttle-seconds:60}")
    private long throttleSeconds;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private NotificationService notificationService;

    /**
     * 读接口兜底触发：同一进程内 throttle-seconds 内只真正执行一次。
     * 归档失败不重置节流窗口，避免持续失败时每个读请求都重扫一遍，下一轮读或定时任务再重试。
     *
     * @return 本次归档的任务条数
     */
    public int archiveIfDue() {
        long now = System.currentTimeMillis();
        long last = lastArchiveAt.get();
        if (now - last < Math.max(throttleSeconds, 0) * 1000L) {
            return 0;
        }
        if (!lastArchiveAt.compareAndSet(last, now)) {
            return 0;
        }
        return archiveNow();
    }

    /**
     * 立即执行一次归档（定时任务与启动兜底使用），不受节流限制。
     *
     * @return 本次归档的任务条数
     */
    public int archiveNow() {
        try {
            List<String> archivedIds = personalTaskService.archiveCompletedTasks();
            if (archivedIds.isEmpty()) {
                return 0;
            }
            // 归档事务已提交，再清理这些任务的截止类通知，避免已完成任务残留脏未读提醒
            notificationService.clearDeadlineNotifications(archivedIds);
            return archivedIds.size();
        } catch (RuntimeException e) {
            log.warn("自动归档失败，本轮跳过（下次读取或定时任务重试）", e);
            return 0;
        }
    }
}
