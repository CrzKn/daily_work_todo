package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.mapper.PersonalTaskMapper;
import com.daily_work_todo.service.PersonalTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

/**
 * 个人任务表(PersonalTask)表服务实现类
 *
 * @author makejava
 * @since 2026-11-07 20:33:13
 */
@Slf4j
@Service
public class PersonalTaskServiceImpl extends ServiceImpl<PersonalTaskMapper, PersonalTask> implements PersonalTaskService {

    /** 已归档状态id */
    private static final String STATUS_ARCHIVED_ID = "status_archived";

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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int archiveCompletedTasks() {
        LocalDate today = LocalDate.now();
        List<PersonalTask> doneTasks = lambdaQuery()
                .inSql(PersonalTask::getPtStatusId,
                        "SELECT pt_status_id FROM pt_status WHERE delete_status = 0 AND is_history = 1 AND pt_status_id <> '"
                                + STATUS_ARCHIVED_ID + "'")
                .list();
        int archived = 0;
        for (PersonalTask task : doneTasks) {
            Date ref = task.getArchivedTime() != null ? task.getArchivedTime() : task.getUpdatedTime();
            if (ref == null) {
                continue;
            }
            LocalDate refDate = ref.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            if (!refDate.isBefore(today)) {
                continue;
            }
            boolean ok = lambdaUpdate()
                    .eq(PersonalTask::getPtId, task.getPtId())
                    .set(PersonalTask::getPtStatusId, STATUS_ARCHIVED_ID)
                    .set(PersonalTask::getUpdatedTime, new Date())
                    .update();
            if (!ok) {
                // 事务内抛异常回滚，避免出现只归档一部分的中间态
                throw new IllegalStateException("自动归档失败：任务可能已被删除，已回滚");
            }
            archived++;
        }
        if (archived > 0) {
            log.info("自动归档完成，共归档 {} 条任务", archived);
        }
        return archived;
    }
}
