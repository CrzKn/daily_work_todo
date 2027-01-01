package com.daily_work_todo.schedule;

import com.daily_work_todo.service.AutoArchiveCoordinator;
import com.daily_work_todo.service.DataBackupService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日自动备份：把全量数据写成 auto-yyyy-MM-dd.json 存到数据目录的 backup 子目录，
 * 保留最近 N 份（backup.retain-count），保证误删/误覆盖后可以回到最近一周内任意一天。
 * 备份失败只记日志，不影响任何业务读写。
 */
@Slf4j
@Component
public class BackupScheduler {

    @Autowired
    private DataBackupService dataBackupService;

    @Autowired
    private AutoArchiveCoordinator autoArchiveCoordinator;

    /** 是否启用每日自动备份，可用 backup.enabled=false 关闭 */
    @Value("${backup.enabled:true}")
    private boolean enabled;

    /**
     * 每天 00:20 执行一次（可通过 backup.cron 覆盖），
     * 位于周期任务生成（00:05）、自动归档（00:10）之后，通知清理（00:30）之前。
     */
    @Scheduled(cron = "${backup.cron:0 20 0 * * ?}", zone = "Asia/Shanghai")
    public void backupDaily() {
        if (!enabled) return;
        try {
            dataBackupService.backupDailyNow();
        } catch (RuntimeException e) {
            log.warn("每日自动备份失败，本轮跳过（数据不受影响，下次触发再试）", e);
        }
    }

    /**
     * 应用启动后补一份当天备份，覆盖「整夜/整天未打开应用」「休眠跨天」导致定时任务错过的场景；
     * 先补跑一次归档，保证备份内容包含归档后的最新状态。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void backupOnStartup() {
        if (!enabled) return;
        try {
            autoArchiveCoordinator.archiveNow();
        } catch (RuntimeException e) {
            log.warn("启动补归档失败，继续补备份", e);
        }
        try {
            if (dataBackupService.backupTodayIfMissing()) {
                log.info("已补当天的自动备份（启动时发现今日尚未备份）");
            }
        } catch (RuntimeException e) {
            log.warn("启动补备份失败（不影响使用）", e);
        }
    }
}
