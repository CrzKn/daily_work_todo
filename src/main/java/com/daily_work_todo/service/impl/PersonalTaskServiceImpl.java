package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.mapper.PersonalTaskMapper;
import com.daily_work_todo.service.PersonalTaskService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 个人任务表(PersonalTask)表服务实现类
 *
 * @author makejava
 * @since 2026-11-07 20:33:13
 */
@Service
public class PersonalTaskServiceImpl extends ServiceImpl<PersonalTaskMapper, PersonalTask> implements PersonalTaskService {

    @Override
    public PageResult<PersonalTask> pageBoardTasks(PersonalTaskQuery query) {
        query.normalize();
        long total = baseMapper.countBoardTasks(query);
        long page = query.normalizedPage();
        long size = query.normalizedSize();
        List<PersonalTask> records = total == 0
                ? List.of()
                : baseMapper.selectBoardTasks(query, query.offset(), size);
        return PageResult.of(total, records, page, size);
    }

    @Override
    public PageResult<PersonalTask> pageHistoryTasks(PersonalTaskQuery query) {
        query.normalize();
        long total = baseMapper.countHistoryTasks(query);
        long page = query.normalizedPage();
        long size = query.normalizedSize();
        List<PersonalTask> records = total == 0
                ? List.of()
                : baseMapper.selectHistoryTasks(query, query.offset(), size);
        return PageResult.of(total, records, page, size);
    }
}
