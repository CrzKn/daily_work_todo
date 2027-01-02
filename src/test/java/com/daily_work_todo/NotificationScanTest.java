package com.daily_work_todo;

import com.daily_work_todo.entity.Notification;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.mapper.PersonalTaskMapper;
import com.daily_work_todo.service.NotificationService;
import com.daily_work_todo.service.PersonalTaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 截止提醒扫描回归测试：
 * 1) 已归档 / 已完成（is_history=1）且带历史截止时间的任务不再进入扫描集合；
 * 2) 候选任务按主键 keyset 分批处理，超过单批 500 条时不漏不重；
 * 3) 临近阈值外（24 小时之后）的任务不提醒，重复扫描不产生重复通知。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dwt_notification_scan_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "DWT_DATA_DIR=target/test-data",
        "backup.enabled=false"
})
class NotificationScanTest {

    private static final long HOUR = 60L * 60 * 1000;
    private static final int ARCHIVED_COUNT = 600;
    private static final int OVERDUE_COUNT = 505;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PersonalTaskMapper personalTaskMapper;

    @Test
    void scanSkipsArchivedTasksAndBatchesOverdueCandidates() {
        Date now = new Date();

        // 历史积压：已归档 / 已完成任务保留了过去的截止时间，不应再生成提醒
        List<PersonalTask> history = new ArrayList<>();
        for (int i = 0; i < ARCHIVED_COUNT; i++) {
            history.add(task("归档任务" + i, "status_archived",
                    new Date(now.getTime() - 5 * 24 * HOUR), new Date(now.getTime() - 4 * 24 * HOUR)));
        }
        history.add(task("已完成任务", "status_done",
                new Date(now.getTime() - 5 * HOUR), new Date(now.getTime() - 4 * HOUR)));
        assertTrue(personalTaskService.saveBatch(history), "历史任务写入失败");

        // 活跃候选：505 条已逾期（跨过单批 500 的上限）+ 1 条 2 小时内到期
        List<PersonalTask> overdue = new ArrayList<>();
        for (int i = 0; i < OVERDUE_COUNT; i++) {
            overdue.add(task("逾期任务" + i, "status_todo", new Date(now.getTime() - (i + 2) * HOUR), null));
        }
        assertTrue(personalTaskService.saveBatch(overdue), "逾期任务写入失败");
        PersonalTask soon = task("即将到期任务", "status_todo", new Date(now.getTime() + 2 * HOUR), null);
        assertTrue(personalTaskService.save(soon), "临近到期任务写入失败");
        // 24 小时之外不提醒
        assertTrue(personalTaskService.save(task("远期任务", "status_todo",
                new Date(now.getTime() + 3 * 24 * HOUR), null)), "远期任务写入失败");

        // SQL 层已排除历史任务：候选集合逐批取完应只包含活跃候选，且能跨过单批上限
        Date scanUpperBound = new Date(now.getTime() + 24 * HOUR);
        List<PersonalTask> candidates = new ArrayList<>();
        String lastPtId = null;
        while (true) {
            List<PersonalTask> batch = personalTaskMapper.selectDeadlineScanBatch(scanUpperBound, lastPtId, 500);
            if (batch.isEmpty()) {
                break;
            }
            candidates.addAll(batch);
            if (batch.size() < 500) {
                break;
            }
            lastPtId = batch.get(batch.size() - 1).getPtId();
        }
        assertEquals(OVERDUE_COUNT + 1, candidates.size(), "扫描候选应只含活跃未完成任务");
        assertTrue(candidates.stream().allMatch(candidate -> candidate.getArchivedTime() == null),
                "已归档 / 已完成任务不应进入扫描候选");

        int created = notificationService.scanDeadlineNotifications();
        long expected = OVERDUE_COUNT + 1L;
        assertEquals(expected, created, "只应为活跃未完成任务生成提醒");
        assertEquals(expected, notificationService.count(), "归档/已完成任务不应产生通知");
        assertEquals(OVERDUE_COUNT, notificationService.lambdaQuery()
                .eq(Notification::getType, NotificationService.TYPE_OVERDUE).count());
        assertEquals(1L, notificationService.lambdaQuery()
                .eq(Notification::getType, NotificationService.TYPE_DEADLINE_SOON).count());
        assertEquals(0L, notificationService.lambdaQuery()
                        .likeRight(Notification::getBizKey, NotificationService.TYPE_OVERDUE + ":" + history.get(0).getPtId() + ":")
                        .count(),
                "已归档任务的截止提醒应被过滤，不应产生死通知");

        // 重复扫描：已存在的业务键全部跳过，不产生重复通知
        assertEquals(0, notificationService.scanDeadlineNotifications());
        assertEquals(expected, notificationService.count());
    }

    private PersonalTask task(String title, String statusId, Date deadline, Date archivedTime) {
        PersonalTask task = new PersonalTask();
        task.setTitle(title);
        task.setContent("");
        task.setPtStatusId(statusId);
        task.setDeadlineTime(deadline);
        task.setArchivedTime(archivedTime);
        task.setCreatedTme(new Date());
        return task;
    }
}
