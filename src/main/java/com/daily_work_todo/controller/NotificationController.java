package com.daily_work_todo.controller;

import com.daily_work_todo.entity.Notification;
import com.daily_work_todo.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 站内通知控制层
 */
@RestController
@RequestMapping("/notification")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    /**
     * 查询通知列表，按创建时间降序
     */
    @GetMapping("/list")
    public List<Notification> list(@RequestParam(value = "unreadOnly", defaultValue = "false") boolean unreadOnly,
                                   @RequestParam(value = "limit", required = false) Integer limit) {
        return notificationService.listNotifications(unreadOnly, limit);
    }

    /**
     * 未读通知数量，用于铃铛角标
     */
    @GetMapping("/unreadCount")
    public long unreadCount() {
        return notificationService.unreadCount();
    }

    /**
     * 将指定通知标记为已读
     */
    @PutMapping("/{id}/read")
    public boolean markRead(@PathVariable("id") String id) {
        Notification notification = notificationService.getById(id);
        if (notification == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "通知不存在");
        }
        // 已读通知重复标记视为成功，保持幂等
        if (Integer.valueOf(1).equals(notification.getReadStatus())) {
            return true;
        }
        if (!notificationService.markRead(id)) {
            throw new IllegalStateException("标记已读失败：通知状态可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 全部标记为已读，返回更新的条数
     */
    @PutMapping("/readAll")
    public int markAllRead() {
        return notificationService.markAllRead();
    }

    /**
     * 立即扫描截止日期提醒（定时任务已自动执行，此接口用于手动刷新）
     */
    @PostMapping("/scan")
    public int scan() {
        return notificationService.scanDeadlineNotifications();
    }
}
