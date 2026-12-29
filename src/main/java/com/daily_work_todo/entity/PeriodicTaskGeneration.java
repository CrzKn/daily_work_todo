package com.daily_work_todo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Date;

/**
 * 周期任务生成台账实体类
 * <p>
 * 每条「规则 + 计划日期」至多一条记录，(periodic_task_id, plan_date) 唯一，
 * 用于周期生成的幂等兜底与历史缺口追溯。
 */
@Data
@TableName("periodic_task_generation")
public class PeriodicTaskGeneration implements Serializable {

    private static final long serialVersionUID = 7235621489012745531L;

    /**
     * 台账ID
     */
    @TableId(type = IdType.ASSIGN_UUID)
    private String generationId;

    /**
     * 周期规则ID
     */
    private String periodicTaskId;

    /**
     * 计划日期
     */
    private LocalDate planDate;

    /**
     * 生成的任务ID；处理中或失败时为空
     */
    private String taskId;

    /**
     * 状态：SUCCESS 成功、FAIL 失败、GENERATING 处理中
     */
    private String status;

    /**
     * 失败原因（截断后保存）
     */
    private String failReason;

    /**
     * 创建时间
     */
    private Date createdTime;

    /**
     * 更新时间
     */
    private Date updatedTime;
}
