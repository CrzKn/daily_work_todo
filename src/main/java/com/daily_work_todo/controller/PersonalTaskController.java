package com.daily_work_todo.controller;

import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.dto.RestoreTaskRequest;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 个人任务表(PersonalTask)表控制层
 *
 * @author makejava
 * @since 2026-11-07 20:33:13
 */
@RestController
@RequestMapping("/personalTask")
public class PersonalTaskController {

    /** 已完成状态id */
    private static final String STATUS_DONE_ID = "status_done";
    /** 已归档状态id */
    private static final String STATUS_ARCHIVED_ID = "status_archived";

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    /**
     * 新增个人任务
     */
    @PostMapping
    public boolean save(@RequestBody PersonalTask personalTask) {
        // 新建任务若设置了截止日期，必须严格晚于当前时间
        validateFutureDeadline(personalTask.getDeadlineTime());
        // 创建时间为当前时间，新建时不设置更新时间
        personalTask.setCreatedTme(new Date());
        personalTask.setPtId(UUID.randomUUID().toString());
        // 默认状态为排序字段最小的任务状态
        PtStatus firstStatus = ptStatusService.lambdaQuery()
                .orderByAsc(PtStatus::getPtStatusOrder)
                .last("LIMIT 1")
                .one();
        if (firstStatus != null) {
            personalTask.setPtStatusId(firstStatus.getPtStatusId());
            // 默认状态若已标记为历史，新建即写入归档时间
            if (Integer.valueOf(1).equals(firstStatus.getIsHistory())) {
                personalTask.setArchivedTime(new Date());
            }
        }
        return personalTaskService.save(personalTask);
    }

    /**
     * 根据主键删除个人任务
     */
    @DeleteMapping("/{id}")
    public boolean removeById(@PathVariable("id") String id) {
        return personalTaskService.removeById(id);
    }

    /**
     * 根据主键更新个人任务
     * 状态变更时维护归档时间：进入历史状态写入当前时间，离开历史状态置空，历史状态之间流转保持不变
     * 截止日期置空需显式提交 clearDeadline=true（MyBatis-Plus 默认忽略 null 字段）
     */
    @PutMapping
    public boolean updateById(@RequestBody PersonalTask personalTask) {
        personalTask.setUpdatedTime(new Date());
        String clearArchivedForId = null;
        boolean clearDeadline = Boolean.TRUE.equals(personalTask.getClearDeadline());
        // 方案A：仅当本次提交携带了新的截止日期（非空、非清除操作）时才校验必须晚于当前时间；
        // 未改动截止日期时（deadlineTime 为 null 且非清除）保留原值，即使原值已过期也不阻断编辑。
        if (personalTask.getDeadlineTime() != null && !clearDeadline) {
            validateFutureDeadline(personalTask.getDeadlineTime());
        }
        if (personalTask.getPtId() != null && personalTask.getPtStatusId() != null) {
            PersonalTask old = personalTaskService.getById(personalTask.getPtId());
            if (old != null && !personalTask.getPtStatusId().equals(old.getPtStatusId())) {
                boolean newIsHistory = isHistoryStatus(personalTask.getPtStatusId());
                boolean oldIsHistory = old.getPtStatusId() != null && isHistoryStatus(old.getPtStatusId());
                if (newIsHistory && !oldIsHistory) {
                    // 首次进入历史状态：写入归档时间
                    personalTask.setArchivedTime(new Date());
                } else if (!newIsHistory && oldIsHistory) {
                    // 离开历史状态：需在 update 后显式置空（MyBatis-Plus 默认忽略 null 字段）
                    clearArchivedForId = personalTask.getPtId();
                }
                // 历史状态之间流转：不设置 archivedTime，updateById 忽略 null 以保留原值
            }
        }
        boolean ok = personalTaskService.updateById(personalTask);
        if (ok && clearArchivedForId != null) {
            personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, clearArchivedForId)
                    .set(PersonalTask::getArchivedTime, null)
                    .update();
        }
        if (ok && clearDeadline) {
            personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, personalTask.getPtId())
                    .set(PersonalTask::getDeadlineTime, null)
                    .update();
        }
        return ok;
    }

    /**
     * 恢复已归档任务到指定状态，支持单条与批量恢复。
     * 目标状态必须存在、未删除且非归档（非历史）状态，避免恢复后立即再次被自动归档。
     * 恢复后清空归档时间，任务重新出现在任务看板。
     */
    @PutMapping("/restore")
    public boolean restore(@RequestBody RestoreTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()
                || request.getPtStatusId() == null) {
            return false;
        }
        PtStatus target = ptStatusService.getById(request.getPtStatusId());
        if (target == null || Integer.valueOf(1).equals(target.getDeleteStatus())) {
            return false;
        }
        if (Integer.valueOf(1).equals(target.getIsHistory()) || STATUS_ARCHIVED_ID.equals(target.getPtStatusId())) {
            return false;
        }
        List<String> ids = request.getPtIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return false;
        }
        return personalTaskService.lambdaUpdate()
                .in(PersonalTask::getPtId, ids)
                // 仅恢复当前处于已归档状态的任务
                .eq(PersonalTask::getPtStatusId, STATUS_ARCHIVED_ID)
                .set(PersonalTask::getPtStatusId, target.getPtStatusId())
                .set(PersonalTask::getArchivedTime, null)
                .set(PersonalTask::getUpdatedTime, new Date())
                .update();
    }

    private boolean isHistoryStatus(String statusId) {
        if (statusId == null) {
            return false;
        }
        PtStatus status = ptStatusService.getById(statusId);
        return status != null && Integer.valueOf(1).equals(status.getIsHistory());
    }

    /**
     * 校验截止日期必须严格晚于当前时间（语义边界：等于当前时间也不允许）。
     * 为 null 表示不设置截止日期，直接放行。
     */
    private void validateFutureDeadline(Date deadlineTime) {
        if (deadlineTime == null) {
            return;
        }
        if (!deadlineTime.after(new Date())) {
            throw new IllegalArgumentException("截止日期必须晚于当前时间");
        }
    }

    /**
     * 往日已完成的任务自动转为「已归档」：
     * 完成时间（进入已完成状态时写入的归档时间，缺失时用更新时间兜底）早于今天的任务，第二天自动归档。
     * 归档时间保持完成时间不变，保证历史回看的排序稳定。
     */
    private void autoArchiveCompletedTasks() {
        LocalDate today = LocalDate.now();
        List<PersonalTask> doneTasks = personalTaskService.lambdaQuery()
                .eq(PersonalTask::getPtStatusId, STATUS_DONE_ID)
                .list();
        for (PersonalTask task : doneTasks) {
            Date ref = task.getArchivedTime() != null ? task.getArchivedTime() : task.getUpdatedTime();
            if (ref == null) {
                continue;
            }
            LocalDate refDate = ref.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            if (refDate.isBefore(today)) {
                personalTaskService.lambdaUpdate()
                        .eq(PersonalTask::getPtId, task.getPtId())
                        .set(PersonalTask::getPtStatusId, STATUS_ARCHIVED_ID)
                        .set(PersonalTask::getUpdatedTime, new Date())
                        .update();
            }
        }
    }

    /**
     * 根据主键查询个人任务
     */
    @GetMapping("/{id}")
    public PersonalTask getById(@PathVariable("id") String id) {
        return personalTaskService.getById(id);
    }

    /**
     * 分页查询看板任务：排除已归档，支持关键字、优先级、标签、状态与未分类筛选。
     * 排序为优先级排序值升序 → 创建时间降序 → 更新时间降序，均由数据库完成。
     */
    @GetMapping("/page")
    public PageResult<PersonalTask> page(PersonalTaskQuery query) {
        // 往日已完成的任务先自动归档，看板不再展示
        autoArchiveCompletedTasks();
        return personalTaskService.pageBoardTasks(query);
    }

    /**
     * 分页查询历史任务：仅状态为「已归档」的任务。
     * 支持关键字、优先级、标签、归档时间筛选；筛选与排序均由数据库完成。
     * 排序：归档时间降序（空值排最后）→ 创建时间降序 → 更新时间降序。
     */
    @GetMapping("/history")
    public PageResult<PersonalTask> history(PersonalTaskQuery query) {
        // 往日已完成的任务先自动归档
        autoArchiveCompletedTasks();
        return personalTaskService.pageHistoryTasks(query);
    }
}
