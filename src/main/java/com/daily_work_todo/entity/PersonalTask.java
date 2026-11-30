package com.daily_work_todo.entity;


import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 个人任务表(PersonalTask)表实体类
 *
 * @author makejava
 * @since 2026-11-07 20:33:13
 */
@Data
@TableName("personal_task")
public class PersonalTask implements Serializable {

    private static final long serialVersionUID = 329215318719369585L;
//主键
    @TableId(type = IdType.ASSIGN_UUID)
    private String ptId;
//任务标题
    private String title;
//任务正文（纯文本）
    private String content;
//标签id
    private String tagId;
//创建时间
    private Date createdTme;
//更新时间（ALWAYS：插入时即使为 null 也显式写入，避免被数据库列默认值填充）
    @TableField(insertStrategy = FieldStrategy.ALWAYS)
    private Date updatedTime;
//优先级id
    private String priorityId;
//状态id
    private String ptStatusId;
//任务截止日期
    private Date deadlineTime;
//列内手动排序值，越小越靠前；为空表示未手动排序，按默认规则（优先级+时间）展示
    private Integer sortOrder;
//归档时间，进入历史状态时写入，离开历史状态时清空，可空
    private Date archivedTime;
//清除截止日期的提交标记，仅用于编辑时区分「未传」与「清空」，不落库
    @TableField(exist = false)
    private Boolean clearDeadline;

}

