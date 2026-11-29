package com.daily_work_todo.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PeriodicTaskQuery;
import com.daily_work_todo.entity.PeriodicTask;

/**
 * 周期任务规则表(PeriodicTask)表服务接口
 */
public interface PeriodicTaskService extends IService<PeriodicTask> {

    /**
     * 分页查询未删除的周期规则，并填充下次计划日期与待补生成期数
     */
    PageResult<PeriodicTask> pageRules(PeriodicTaskQuery query);

    /**
     * 补生成所有启用规则从上次生成日期到今天的到期任务，返回本次生成的任务数量
     */
    int generateDueTasks();

    /**
     * 立即补生成指定规则的待生成任务，返回生成数量
     */
    int generatePending(String id);

    /**
     * 重试生成失败的那一期任务
     */
    boolean retry(String id);

    /**
     * 计算并填充下次计划日期与待补生成期数
     */
    void fillPlanInfo(PeriodicTask rule);
}
