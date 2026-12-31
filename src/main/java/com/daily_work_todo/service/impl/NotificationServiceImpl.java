package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.common.AppTime;
import com.daily_work_todo.entity.Notification;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.mapper.NotificationMapper;
import com.daily_work_todo.service.NotificationService;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 站内通知服务实现
 */
@Slf4j
@Service
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification>
        implements NotificationService {

    /** 「临近截止」的提前量：24 小时内到期视为临近 */
    private static final long SOON_WINDOW_MILLIS = 24 * 60 * 60 * 1000L;
    /** 列表默认返回条数 */
    private static final int DEFAULT_LIST_SIZE = 50;
    /** 列表最多返回条数 */
    private static final int MAX_LIST_SIZE = 100;
    /** 批量删除截止类通知时单条 SQL 内允许拼接的任务数上限 */
    private static final int CLEAR_BATCH_SIZE = 100;
    private static final String DATE_PATTERN = "yyyy-MM-dd HH:mm";

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    @Override
    public int createIfAbsent(String type, String title, String content, String bizKey) {
        if (bizKey != null && lambdaQuery().eq(Notification::getBizKey, bizKey).exists()) {
            return 0;
        }
        Notification notification = new Notification();
        notification.setNotificationId(UUID.randomUUID().toString().replace("-", ""));
        notification.setType(type);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setBizKey(bizKey);
        notification.setReadStatus(0);
        notification.setCreatedTime(new Date());
        try {
            return save(notification) ? 1 : 0;
        } catch (DuplicateKeyException e) {
            // 并发扫描时另一线程已插入相同 biz_key，按已存在处理
            return 0;
        }
    }

    @Override
    public int upsertByBizKey(String type, String title, String content, String bizKey) {
        if (bizKey == null || bizKey.isEmpty()) {
            return createIfAbsent(type, title, content, null);
        }
        if (!lambdaQuery().eq(Notification::getBizKey, bizKey).exists()) {
            return createIfAbsent(type, title, content, bizKey);
        }
        // 已存在时只刷新标题与正文，保留原创建时间与已读状态，避免每日置顶或产生新的未读
        baseMapper.update(null, Wrappers.<Notification>lambdaUpdate()
                .eq(Notification::getBizKey, bizKey)
                .set(Notification::getTitle, title)
                .set(Notification::getContent, content));
        return 0;
    }

    @Override
    public int cleanupExpired(int readRetainDays, int unreadRetainDays) {
        // 未读保留期不得短于已读保留期，防止配置写反导致未读通知先被清掉
        int readDays = Math.max(readRetainDays, 1);
        int unreadDays = Math.max(unreadRetainDays, readDays);
        Date readCutoff = daysAgo(readDays);
        Date unreadCutoff = daysAgo(unreadDays);
        return baseMapper.delete(Wrappers.<Notification>lambdaQuery()
                .and(w -> w
                        .nested(n -> n.eq(Notification::getReadStatus, 1)
                                .lt(Notification::getCreatedTime, readCutoff))
                        .or()
                        .nested(n -> n.eq(Notification::getReadStatus, 0)
                                .lt(Notification::getCreatedTime, unreadCutoff))));
    }

    /** 当前时间往前推指定天数 */
    private Date daysAgo(int days) {
        return new Date(System.currentTimeMillis() - days * 24L * 60 * 60 * 1000);
    }

    @Override
    public List<Notification> listNotifications(boolean unreadOnly, Integer limit) {
        int size = limit == null || limit <= 0 ? DEFAULT_LIST_SIZE : Math.min(limit, MAX_LIST_SIZE);
        return lambdaQuery()
                .eq(unreadOnly, Notification::getReadStatus, 0)
                .orderByDesc(Notification::getCreatedTime)
                .last("LIMIT " + size)
                .list();
    }

    @Override
    public long unreadCount() {
        return lambdaQuery().eq(Notification::getReadStatus, 0).count();
    }

    @Override
    public boolean markRead(String notificationId) {
        if (notificationId == null || notificationId.isEmpty()) {
            return false;
        }
        return lambdaUpdate()
                .eq(Notification::getNotificationId, notificationId)
                .eq(Notification::getReadStatus, 0)
                .set(Notification::getReadStatus, 1)
                .set(Notification::getReadTime, new Date())
                .update();
    }

    @Override
    public int markAllRead() {
        return baseMapper.update(null, Wrappers.<Notification>lambdaUpdate()
                .eq(Notification::getReadStatus, 0)
                .set(Notification::getReadStatus, 1)
                .set(Notification::getReadTime, new Date()));
    }

    /**
     * 扫描范围：有截止时间且截止时间在 24 小时内或已过期的未归档任务。
     * 去重键包含任务 ID、通知类型与截止时间，截止时间调整后会生成新的提醒。
     */
    @Override
    public int scanDeadlineNotifications() {
        Date now = new Date();
        Date soon = new Date(now.getTime() + SOON_WINDOW_MILLIS);
        List<PersonalTask> tasks = personalTaskService.lambdaQuery()
                .isNotNull(PersonalTask::getDeadlineTime)
                .le(PersonalTask::getDeadlineTime, soon)
                .list();
        if (tasks.isEmpty()) {
            return 0;
        }
        Set<String> historyStatusIds = historyStatusIds();
        SimpleDateFormat formatter = new SimpleDateFormat(DATE_PATTERN);
        // 通知正文里的时间按业务时区格式化，避免与界面展示的时间口径不一致
        formatter.setTimeZone(TimeZone.getTimeZone(AppTime.ZONE));
        int created = 0;
        for (PersonalTask task : tasks) {
            // 已进入历史状态的视为已完成，不再提醒
            if (task.getPtStatusId() != null && historyStatusIds.contains(task.getPtStatusId())) {
                continue;
            }
            Date deadline = task.getDeadlineTime();
            boolean overdue = deadline.before(now);
            String taskTitle = task.getTitle() == null || task.getTitle().isEmpty() ? "未命名任务" : task.getTitle();
            String type = overdue ? TYPE_OVERDUE : TYPE_DEADLINE_SOON;
            String title = overdue ? "任务已逾期" : "任务即将到期";
            String content = overdue
                    ? "任务「" + taskTitle + "」已于 " + formatter.format(deadline) + " 逾期"
                    : "任务「" + taskTitle + "」将在 " + formatter.format(deadline) + " 到期";
            String bizKey = type + ":" + task.getPtId() + ":" + deadline.getTime();
            try {
                created += createIfAbsent(type, title, content, bizKey);
            } catch (Exception e) {
                log.warn("写入截止提醒失败，任务 {}，业务键 {}", task.getPtId(), bizKey, e);
            }
        }
        if (created > 0) {
            log.info("截止日期提醒扫描完成，新增 {} 条通知", created);
        }
        return created;
    }

    /**
     * 清理某任务的截止类通知：截止时间变更后旧提醒已失效，删除后由下一轮扫描按新时间重新计算
     */
    @Override
    public int clearDeadlineNotifications(String ptId) {
        if (ptId == null || ptId.isEmpty()) {
            return 0;
        }
        return baseMapper.delete(Wrappers.<Notification>lambdaQuery()
                .and(w -> w.likeRight(Notification::getBizKey, TYPE_DEADLINE_SOON + ":" + ptId + ":")
                        .or()
                        .likeRight(Notification::getBizKey, TYPE_OVERDUE + ":" + ptId + ":")));
    }

    /**
     * 批量清理多个任务的截止类通知：同一批内按 biz_key 前缀 OR 拼接，
     * 一条 DELETE 覆盖整批任务，避免逐任务一次数据库往返
     */
    @Override
    public int clearDeadlineNotifications(Collection<String> ptIds) {
        if (ptIds == null || ptIds.isEmpty()) {
            return 0;
        }
        List<String> ids = ptIds.stream()
                .filter(id -> id != null && !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        int deleted = 0;
        for (int i = 0; i < ids.size(); i += CLEAR_BATCH_SIZE) {
            List<String> chunk = ids.subList(i, Math.min(i + CLEAR_BATCH_SIZE, ids.size()));
            deleted += baseMapper.delete(Wrappers.<Notification>lambdaQuery()
                    .and(w -> {
                        for (int j = 0; j < chunk.size(); j++) {
                            if (j > 0) {
                                w.or();
                            }
                            String ptId = chunk.get(j);
                            w.nested(n -> n
                                    .likeRight(Notification::getBizKey, TYPE_DEADLINE_SOON + ":" + ptId + ":")
                                    .or()
                                    .likeRight(Notification::getBizKey, TYPE_OVERDUE + ":" + ptId + ":"));
                        }
                    }));
        }
        return deleted;
    }

    /**
     * 视为已完成的状态集合，用于排除已完成任务
     */
    private Set<String> historyStatusIds() {
        return ptStatusService.lambdaQuery()
                .eq(PtStatus::getIsHistory, 1)
                .list()
                .stream()
                .map(PtStatus::getPtStatusId)
                .collect(Collectors.toCollection(HashSet::new));
    }
}
