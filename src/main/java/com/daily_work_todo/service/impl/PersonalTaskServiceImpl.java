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
import java.util.stream.Collectors;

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
    /** 归档边界所用时区，与定时任务的 zone 保持一致 */
    private static final ZoneId ARCHIVE_ZONE = ZoneId.of("Asia/Shanghai");
    /** 单批集合更新的主键个数上限，避免 IN 条件过长 */
    private static final int ARCHIVE_BATCH_SIZE = 500;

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
    public List<String> archiveCompletedTasks() {
        // 归档边界统一按东八区计算，与周期生成、通知调度器的 zone 保持一致，避免桌面版分发到其他时区后偏移一天
        Date dayStart = Date.from(LocalDate.now(ARCHIVE_ZONE).atStartOfDay(ARCHIVE_ZONE).toInstant());
        // 日期条件下推到 SQL：只取待归档主键，不加载 content 等大字段；时间缺失时用创建时间兜底，避免永久驻留扫描集合
        List<String> dueIds = lambdaQuery()
                .select(PersonalTask::getPtId)
                .inSql(PersonalTask::getPtStatusId,
                        "SELECT pt_status_id FROM pt_status WHERE delete_status = 0 AND is_history = 1 AND pt_status_id <> '"
                                + STATUS_ARCHIVED_ID + "'")
                .apply("COALESCE(archived_time, updated_time, created_tme) < {0}", dayStart)
                .list()
                .stream()
                .map(PersonalTask::getPtId)
                .collect(Collectors.toList());
        if (dueIds.isEmpty()) {
            return List.of();
        }
        Date now = new Date();
        for (int i = 0; i < dueIds.size(); i += ARCHIVE_BATCH_SIZE) {
            List<String> chunk = dueIds.subList(i, Math.min(i + ARCHIVE_BATCH_SIZE, dueIds.size()));
            boolean ok = lambdaUpdate()
                    .in(PersonalTask::getPtId, chunk)
                    .set(PersonalTask::getPtStatusId, STATUS_ARCHIVED_ID)
                    .set(PersonalTask::getUpdatedTime, now)
                    .update();
            if (!ok) {
                // 事务内抛异常回滚，避免出现只归档一部分的中间态
                throw new IllegalStateException("自动归档失败：任务可能已被删除，已回滚");
            }
        }
        log.info("自动归档完成，共归档 {} 条任务", dueIds.size());
        return dueIds;
    }
}
