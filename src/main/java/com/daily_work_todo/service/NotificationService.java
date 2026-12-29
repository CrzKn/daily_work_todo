package com.daily_work_todo.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.daily_work_todo.entity.Notification;

import java.util.Collection;
import java.util.List;

/**
 * 站内通知服务
 */
public interface NotificationService extends IService<Notification> {

    /** 临近截止提醒 */
    String TYPE_DEADLINE_SOON = "DEADLINE_SOON";
    /** 已逾期提醒 */
    String TYPE_OVERDUE = "OVERDUE";
    /** 周期任务生成成功 */
    String TYPE_PERIODIC_SUCCESS = "PERIODIC_SUCCESS";
    /** 周期任务生成失败 */
    String TYPE_PERIODIC_FAIL = "PERIODIC_FAIL";

    /**
     * 按业务去重键创建通知，已存在相同键时跳过
     *
     * @return 实际新增条数（0 或 1）
     */
    int createIfAbsent(String type, String title, String content, String bizKey);

    /**
     * 按业务去重键写入通知：不存在则新增，已存在则只更新标题与正文。
     * 不重置创建时间与已读状态，避免周期性成功通知每日置顶、每日产生未读。
     *
     * @return 实际新增条数（0 或 1）
     */
    int upsertByBizKey(String type, String title, String content, String bizKey);

    /**
     * 清理过期通知：已读超过保留天数、未读超过保留天数的记录删除
     *
     * @param readRetainDays   已读通知保留天数
     * @param unreadRetainDays 未读通知保留天数，小于已读保留天数时按已读保留天数处理
     * @return 实际删除条数
     */
    int cleanupExpired(int readRetainDays, int unreadRetainDays);

    /**
     * 查询通知列表，按创建时间降序
     *
     * @param unreadOnly 是否只看未读
     * @param limit      返回条数上限，默认 50，最大 100
     */
    List<Notification> listNotifications(boolean unreadOnly, Integer limit);

    /**
     * 未读通知数量
     */
    long unreadCount();

    /**
     * 将指定通知标记为已读，已是已读状态时不做处理
     */
    boolean markRead(String notificationId);

    /**
     * 全部标记为已读
     *
     * @return 实际更新的条数
     */
    int markAllRead();

    /**
     * 扫描截止日期临近与已逾期的任务并生成提醒，重复扫描不会产生重复通知
     *
     * @return 本次新增通知条数
     */
    int scanDeadlineNotifications();

    /**
     * 清理某任务的截止类通知（临近截止、已逾期），用于截止时间变更后按新时间重新计算
     *
     * @return 实际删除条数
     */
    int clearDeadlineNotifications(String ptId);

    /**
     * 批量清理多个任务的截止类通知，用于任务删除、进入完成态后回收失效提醒
     *
     * @return 实际删除条数
     */
    int clearDeadlineNotifications(Collection<String> ptIds);
}
