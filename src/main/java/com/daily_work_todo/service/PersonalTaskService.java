package com.daily_work_todo.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.entity.PersonalTask;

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
}
