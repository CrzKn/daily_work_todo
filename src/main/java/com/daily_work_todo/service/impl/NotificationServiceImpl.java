package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.common.AppTime;
import com.daily_work_todo.entity.Notification;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.mapper.NotificationMapper;
import com.daily_work_todo.mapper.PersonalTaskMapper;
import com.daily_work_todo.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;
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
    /** 截止扫描单批加载条数：keyset 分页，避免一次性加载历史积压 */
    private static final int SCAN_BATCH_SIZE = 500;
    /** 单轮扫描最多处理的批次数，异常数据兜底，避免无限循环 */
    private static final int SCAN_MAX_BATCHES = 100;
    private static final String DATE_PATTERN = "yyyy-MM-dd HH:mm";

    @Autowired
    private PersonalTaskMapper personalTaskMapper;

    @Override
    public int createIfAbsent(String type, String title, String content, String bizKey) {
        if (bizKey != null && lambdaQuery().eq(Notification::getBizKey, bizKey).exists()) {
            return 0;
        }
        Notification notification = buildNotification(type, title, content, bizKey);
        try {
            return save(notification) ? 1 : 0;
        } catch (DuplicateKeyException e) {
            // 并发扫描时另一线程已插入相同 biz_key，按已存在处理
            return 0;
        }
    }

    /** 构建待写入的通知实体，主键交由 @TableId(ASSIGN_UUID) 生成 */
    private Notification buildNotification(String type, String title, String content, String bizKey) {
        Notification notification = new Notification();
        notification.setType(type);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setBizKey(bizKey);
        notification.setReadStatus(0);
        notification.setCreatedTime(new Date());
        return notification;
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
     * 截止提醒扫描。
     * 扫描范围全部下推到 SQL：有截止时间、截止时间不晚于当前时间 + 24h、未归档（archived_time 为空）、
     * 状态不属于 is_history=1。已归档/已完成任务不再进入结果集，候选集合不会随归档历史单调增长。
     * 按主键 keyset 分批读取，每批用一次 IN 查出已存在的业务键、只为缺失项写入，
     * 替代原先「全量 list + 每任务一次 exists」的扫描方式。
     * 去重键包含任务 ID、通知类型与截止时间，截止时间调整后会生成新的提醒。
     */
    @Override
    public int scanDeadlineNotifications() {
        Date now = new Date();
        Date soon = new Date(now.getTime() + SOON_WINDOW_MILLIS);
        SimpleDateFormat formatter = new SimpleDateFormat(DATE_PATTERN);
        // 通知正文里的时间按业务时区格式化，避免与界面展示的时间口径不一致
        formatter.setTimeZone(TimeZone.getTimeZone(AppTime.ZONE));
        int created = 0;
        String lastPtId = null;
        for (int round = 0; round < SCAN_MAX_BATCHES; round++) {
            List<PersonalTask> batch = personalTaskMapper.selectDeadlineScanBatch(soon, lastPtId, SCAN_BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            created += saveDeadlineNotifications(batch, now, formatter);
            if (batch.size() < SCAN_BATCH_SIZE) {
                break;
            }
            lastPtId = batch.get(batch.size() - 1).getPtId();
            if (round == SCAN_MAX_BATCHES - 1) {
                log.warn("截止日期提醒扫描达到单轮批次上限 {}，剩余任务留待下一轮", SCAN_MAX_BATCHES);
            }
        }
        if (created > 0) {
            log.info("截止日期提醒扫描完成，新增 {} 条通知", created);
        }
        return created;
    }

    /**
     * 为一批候选任务写入缺失的截止类通知：
     * 批内先按业务键去重，再一次性查出已存在的键，只为缺失项 insert，避免逐任务点查。
     */
    private int saveDeadlineNotifications(List<PersonalTask> batch, Date now, SimpleDateFormat formatter) {
        Map<String, Notification> pending = new LinkedHashMap<>();
        for (PersonalTask task : batch) {
            Date deadline = task.getDeadlineTime();
            boolean overdue = deadline.before(now);
            String type = overdue ? TYPE_OVERDUE : TYPE_DEADLINE_SOON;
            String taskTitle = task.getTitle() == null || task.getTitle().isEmpty() ? "未命名任务" : task.getTitle();
            String content = overdue
                    ? "任务「" + taskTitle + "」已于 " + formatter.format(deadline) + " 逾期"
                    : "任务「" + taskTitle + "」将在 " + formatter.format(deadline) + " 到期";
            String bizKey = type + ":" + task.getPtId() + ":" + deadline.getTime();
            pending.computeIfAbsent(bizKey, key -> buildNotification(type,
                    overdue ? "任务已逾期" : "任务即将到期", content, key));
        }
        if (pending.isEmpty()) {
            return 0;
        }
        Set<String> existing = baseMapper.selectObjs(Wrappers.<Notification>lambdaQuery()
                        .select(Notification::getBizKey)
                        .in(Notification::getBizKey, pending.keySet()))
                .stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .collect(Collectors.toSet());
        int created = 0;
        for (Map.Entry<String, Notification> entry : pending.entrySet()) {
            if (existing.contains(entry.getKey())) {
                continue;
            }
            try {
                created += save(entry.getValue()) ? 1 : 0;
            } catch (DuplicateKeyException e) {
                // 并发扫描（启动/定时/手动）下另一线程已插入相同 biz_key，按已存在处理
            } catch (Exception e) {
                log.warn("写入截止提醒失败，业务键 {}", entry.getKey(), e);
            }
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
}
