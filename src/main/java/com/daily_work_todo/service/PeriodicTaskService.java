package com.daily_work_todo.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PeriodicTaskQuery;
import com.daily_work_todo.entity.PeriodicTask;

import java.time.LocalDate;
import java.util.List;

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

    /**
     * 判断指定日期是否为该规则（按传入的周期定义）的到期日，且不早于开始日期
     */
    boolean isDueDate(PeriodicTask rule, LocalDate date);

    /**
     * 历史缺口追溯：返回规则在 [from, to] 内应生成、但台账无成功记录的到期日期。
     * 仅追溯台账已开始记录的区间（早于台账首条记录的期不参与），避免把台账启用前的历史期误判为缺口。
     *
     * @param id   规则ID
     * @param from 起始日期（可空，空则从台账首条记录起）
     * @param to   截止日期（可空，空则到今天；超过今天按今天）
     */
    List<LocalDate> findMissingPlanDates(String id, LocalDate from, LocalDate to);
}
