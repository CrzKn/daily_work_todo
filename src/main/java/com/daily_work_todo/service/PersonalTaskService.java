package com.daily_work_todo.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.entity.PersonalTask;

import java.util.List;

/**
 * 个人任务表(PersonalTask)表服务接口
 *
 * @author makejava
 * @since 2026-11-07 20:33:13
 */
public interface PersonalTaskService extends IService<PersonalTask> {

    /**
     * 分页查询看板任务，筛选与排序在数据库完成
     */
    PageResult<PersonalTask> pageBoardTasks(PersonalTaskQuery query);

    /**
     * 分页查询已归档任务，筛选与排序在数据库完成
     */
    PageResult<PersonalTask> pageHistoryTasks(PersonalTaskQuery query);

    /**
     * 往日已完成的任务自动转为「已归档」：
     * 所有「视为已完成」（is_history=1）且非「已归档」的未删除状态下，
     * 完成时间（归档时间，缺失时依次用更新时间、创建时间兜底）早于今天的任务，第二天自动归档。
     * 归档时间保持完成时间不变，保证历史回看的排序稳定。
     * 日期条件下推到 SQL，只取待归档主键后按批集合更新，避免全量加载与逐条写。
     * 单事务执行：任一批写库未生效即抛 IllegalStateException 整体回滚，由调用方决定是否影响本次读取。
     *
     * @return 本次归档的任务主键列表，供调用方清理对应的截止类通知
     */
    List<String> archiveCompletedTasks();
}
