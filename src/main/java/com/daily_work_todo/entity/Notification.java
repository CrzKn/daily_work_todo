package com.daily_work_todo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 站内通知表(Notification)表实体类
 */
@Data
@TableName("notification")
public class Notification implements Serializable {

    private static final long serialVersionUID = 329215318719369587L;

    /** 通知ID */
    @TableId(type = IdType.ASSIGN_UUID)
    private String notificationId;

    /** 通知类型：DEADLINE_SOON / OVERDUE / PERIODIC_SUCCESS / PERIODIC_FAIL */
    private String type;

    /** 通知标题 */
    private String title;

    /** 通知正文 */
    private String content;

    /** 业务去重键，同一键只生成一条通知 */
    private String bizKey;

    /** 已读状态：0-未读，1-已读 */
    private Integer readStatus;

    /** 已读时间 */
    private Date readTime;

    /** 创建时间 */
    private Date createdTime;
}
