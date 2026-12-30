package com.daily_work_todo.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.daily_work_todo.entity.PtStatus;

/**
 * 任务状态表(PtStatus)表服务接口
 *
 * @author makejava
 * @since 2026-11-07 22:45:31
 */
public interface PtStatusService extends IService<PtStatus> {

    /**
     * 校验「排序最小的未删除状态不能是历史状态」这一全局不变量。
     * 新建任务默认落到排序最小的状态，若该状态同时是历史状态，任务会一创建就被视为已完成。
     * 任何会改变「谁是最小状态」的操作（新增、改排序、改视为已完成、删除）都必须调用本方法。
     *
     * @param pending    本次变更后的候选状态，字段为 null 时沿用库中原值；不存在于库中时按新增处理；可为 null
     * @param removingId 本次要软删除的状态 id，校验时从候选集合中剔除；可为 null
     */
    void validateDefaultStatusNotHistory(PtStatus pending, String removingId);
}
