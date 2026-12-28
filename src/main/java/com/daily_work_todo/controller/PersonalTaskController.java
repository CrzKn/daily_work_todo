package com.daily_work_todo.controller;

import com.daily_work_todo.dto.BatchTaskRequest;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.dto.RestoreTaskRequest;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.Prioritys;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PrioritysService;
import com.daily_work_todo.service.PtStatusService;
import com.daily_work_todo.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    /** 已归档状态id */
    private static final String STATUS_ARCHIVED_ID = "status_archived";
    /** 列内手动排序的步长，留出插入空间 */
    private static final int SORT_STEP = 1000;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private PrioritysService prioritysService;

    @Autowired
    private NotificationService notificationService;

    /**
     * 新增个人任务
     */
    @PostMapping
    public boolean save(@RequestBody PersonalTask personalTask) {
        // 新建任务若设置了截止日期，必须严格晚于当前时间
        validateFutureDeadline(personalTask.getDeadlineTime());
        // 创建时间为当前时间，新建时不设置更新时间；主键由 MyBatis-Plus ASSIGN_UUID 自动生成
        personalTask.setCreatedTme(new Date());
        // 默认状态为排序字段最小的未删除状态
        PtStatus firstStatus = ptStatusService.lambdaQuery()
                .eq(PtStatus::getDeleteStatus, 0)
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
        String movedTaskId = null;
        boolean clearDeadline = Boolean.TRUE.equals(personalTask.getClearDeadline());
        // 方案A：仅当本次提交携带了新的截止日期（非空、非清除操作）时才校验必须晚于当前时间；
        // 未改动截止日期时（deadlineTime 为 null 且非清除）保留原值，即使原值已过期也不阻断编辑。
        if (personalTask.getDeadlineTime() != null && !clearDeadline) {
            validateFutureDeadline(personalTask.getDeadlineTime());
        }
        PersonalTask old = personalTask.getPtId() == null ? null : personalTaskService.getById(personalTask.getPtId());
        // 截止时间是否真正发生变化（含清除），用于清理旧的临近截止/逾期通知
        boolean deadlineChanged = false;
        if (old != null) {
            Date oldDeadline = old.getDeadlineTime();
            if (clearDeadline) {
                deadlineChanged = oldDeadline != null;
            } else if (personalTask.getDeadlineTime() != null) {
                deadlineChanged = oldDeadline == null
                        || oldDeadline.getTime() != personalTask.getDeadlineTime().getTime();
            }
        }
        if (old != null && personalTask.getPtStatusId() != null) {
            if (!personalTask.getPtStatusId().equals(old.getPtStatusId())) {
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
                // 跨列移动后按目标列是否已有手动排序选择默认归位或按优先级插入
                movedTaskId = personalTask.getPtId();
            }
        }
        boolean ok = personalTaskService.updateById(personalTask);
        if (ok && clearArchivedForId != null) {
            personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, clearArchivedForId)
                    .set(PersonalTask::getArchivedTime, null)
                    .update();
        }
        if (ok && movedTaskId != null) {
            ok = placeMovedTaskByPriority(movedTaskId, personalTask.getPtStatusId());
        }
        if (ok && clearDeadline) {
            personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, personalTask.getPtId())
                    .set(PersonalTask::getDeadlineTime, null)
                    .update();
        }
        if (ok && deadlineChanged) {
            // 截止时间变了，旧的临近截止/逾期通知已失效，删除后由下一轮扫描按新时间重算
            notificationService.clearDeadlineNotifications(personalTask.getPtId());
        }
        return ok;
    }

    /**
     * 列内手动排序：按 ptIds 的先后顺序重写该状态列内任务的排序值（从 1000 起按 1000 递增）。
     * 未出现在 ptIds 中的任务（如未加载的分页数据）保持原排序值，排在手动排序之后。
     * 仅对当前仍处于该状态的任务生效，避免拖拽期间状态被其他操作修改造成串列。
     */
    @PutMapping("/sort")
    public boolean sortWithinColumn(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtStatusId() == null
                || request.getPtIds() == null || request.getPtIds().isEmpty()) {
            return false;
        }
        String statusId = request.getPtStatusId();
        List<String> ids = request.getPtIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return false;
        }
        return rewriteColumnSort(statusId, ids);
    }

    private boolean rewriteColumnSort(String statusId, List<String> ids) {
        Map<String, PersonalTask> taskMap = new HashMap<>();
        for (PersonalTask task : personalTaskService.listByIds(ids)) {
            taskMap.put(task.getPtId(), task);
        }
        int order = SORT_STEP;
        boolean allOk = true;
        for (String id : ids) {
            PersonalTask task = taskMap.get(id);
            // 只重排仍在该列的任务；顺序未变化时跳过写库
            if (task != null && statusId.equals(task.getPtStatusId())
                    && (task.getSortOrder() == null || task.getSortOrder() != order)) {
                boolean ok = personalTaskService.lambdaUpdate()
                        .eq(PersonalTask::getPtId, id)
                        .eq(PersonalTask::getPtStatusId, statusId)
                        .set(PersonalTask::getSortOrder, order)
                        .update();
                if (!ok) allOk = false;
            }
            order += SORT_STEP;
        }
        return allOk;
    }

    /**
     * 跨列移动后的归位：目标列没有手动排序时清空排序值，按默认规则展示；
     * 已有手动排序时，将移入任务放到首个更低优先级任务之前，并保留其他任务的相对顺序。
     */
    private boolean placeMovedTaskByPriority(String taskId, String statusId) {
        PersonalTask moved = personalTaskService.getById(taskId);
        if (moved == null || !statusId.equals(moved.getPtStatusId())) {
            return false;
        }
        List<PersonalTask> targetTasks = new ArrayList<>(personalTaskService.lambdaQuery()
                .eq(PersonalTask::getPtStatusId, statusId)
                .ne(PersonalTask::getPtId, taskId)
                .list());
        boolean hasManualSort = targetTasks.stream().anyMatch(task -> task.getSortOrder() != null);
        if (!hasManualSort) {
            if (moved.getSortOrder() == null) {
                return true;
            }
            return personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, taskId)
                    .set(PersonalTask::getSortOrder, null)
                    .update();
        }

        Map<String, Integer> priorityOrders = new HashMap<>();
        for (Prioritys priority : prioritysService.list()) {
            priorityOrders.put(priority.getPriorityId(), priority.getPriorityOrder());
        }
        // 与看板 SQL 使用相同的现有任务顺序，避免插入后其他任务的位置发生变化
        targetTasks.sort(Comparator
                .comparingInt((PersonalTask task) -> task.getSortOrder() == null ? 1 : 0)
                .thenComparing(PersonalTask::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(task -> priorityOrderOf(task, priorityOrders))
                .thenComparing(PersonalTask::getCreatedTme,
                        Comparator.nullsLast(Comparator.<Date>reverseOrder()))
                .thenComparing(PersonalTask::getUpdatedTime,
                        Comparator.nullsLast(Comparator.<Date>reverseOrder()))
                .thenComparing(PersonalTask::getPtId));

        int movedPriority = priorityOrderOf(moved, priorityOrders);
        int insertIndex = 0;
        while (insertIndex < targetTasks.size()
                && priorityOrderOf(targetTasks.get(insertIndex), priorityOrders) <= movedPriority) {
            insertIndex++;
        }
        targetTasks.add(insertIndex, moved);
        return rewriteColumnSort(statusId, targetTasks.stream()
                .map(PersonalTask::getPtId)
                .collect(Collectors.toList()));
    }

    private int priorityOrderOf(PersonalTask task, Map<String, Integer> priorityOrders) {
        Integer order = priorityOrders.get(task.getPriorityId());
        return order == null ? Integer.MAX_VALUE : order;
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

    /**
     * 批量删除任务（物理删除，不可恢复）。
     */
    @DeleteMapping("/batch")
    public boolean batchDelete(@RequestBody List<String> ptIds) {
        if (ptIds == null || ptIds.isEmpty()) {
            return false;
        }
        List<String> ids = ptIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return false;
        }
        return personalTaskService.removeByIds(ids);
    }

    /**
     * 批量修改任务状态。
     * 状态变更时维护归档时间：进入历史状态写入当前时间，离开历史状态置空。
     */
    @PutMapping("/batch/status")
    public boolean batchUpdateStatus(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()
                || request.getPtStatusId() == null) {
            return false;
        }
        PtStatus target = ptStatusService.getById(request.getPtStatusId());
        if (target == null || Integer.valueOf(1).equals(target.getDeleteStatus())) {
            throw new IllegalArgumentException("目标状态不存在或已删除");
        }
        // 不允许批量把状态改为历史/归档状态，避免批量归档后任务从看板消失
        if (Integer.valueOf(1).equals(target.getIsHistory()) || STATUS_ARCHIVED_ID.equals(target.getPtStatusId())) {
            throw new IllegalArgumentException("目标状态不能是历史或归档状态");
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
        // 逐任务处理：需要根据旧状态决定归档时间的处理方式
        List<PersonalTask> tasks = personalTaskService.listByIds(ids);
        boolean allOk = true;
        // 离开历史状态的任务需显式清空归档时间：updateById 忽略 null 字段，收集后统一批量置空
        List<String> clearArchivedIds = new ArrayList<>();
        for (PersonalTask task : tasks) {
            if (task.getPtStatusId() != null && task.getPtStatusId().equals(target.getPtStatusId())) {
                // 状态未变，跳过
                continue;
            }
            boolean newIsHistory = Integer.valueOf(1).equals(target.getIsHistory());
            boolean oldIsHistory = task.getPtStatusId() != null && isHistoryStatus(task.getPtStatusId());
            PersonalTask update = new PersonalTask();
            update.setPtId(task.getPtId());
            update.setPtStatusId(target.getPtStatusId());
            update.setUpdatedTime(new Date());
            if (newIsHistory && !oldIsHistory) {
                // 首次进入历史状态：写入归档时间
                update.setArchivedTime(new Date());
            } else if (!newIsHistory && oldIsHistory) {
                // 离开历史状态：updateById 不会写入 null，循环结束后统一显式清空
                clearArchivedIds.add(task.getPtId());
            }
            // 历史状态之间流转：不设置 archivedTime，保留原值
            boolean ok = personalTaskService.updateById(update);
            if (ok) {
                // 与单条跨列拖拽一致：默认归位或按优先级插入已有手动顺序
                ok = placeMovedTaskByPriority(task.getPtId(), target.getPtStatusId());
            } else {
                // 更新失败则不清理，避免仅清空归档时间造成状态与完成时间不一致
                clearArchivedIds.remove(task.getPtId());
            }
            if (!ok) allOk = false;
        }
        if (!clearArchivedIds.isEmpty()) {
            boolean cleared = personalTaskService.lambdaUpdate()
                    .in(PersonalTask::getPtId, clearArchivedIds)
                    .set(PersonalTask::getArchivedTime, null)
                    .update();
            if (!cleared) allOk = false;
        }
        return allOk;
    }

    /**
     * 批量修改任务优先级。priorityId 可传 null 表示清除优先级。
     */
    @PutMapping("/batch/priority")
    public boolean batchUpdatePriority(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()) {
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
        String priorityId = request.getPriorityId();
        // 空字符串视为清除优先级
        if (priorityId != null && priorityId.isEmpty()) priorityId = null;
        return personalTaskService.lambdaUpdate()
                .in(PersonalTask::getPtId, ids)
                .set(PersonalTask::getPriorityId, priorityId)
                .set(PersonalTask::getUpdatedTime, new Date())
                .update();
    }

    /**
     * 批量修改任务标签。
     * tagMode: replace（整体替换）、append（追加，避免重复）、remove（移除）。
     * 未传 tagMode 时默认为 replace。
     */
    @PutMapping("/batch/tag")
    public boolean batchUpdateTag(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()
                || request.getTagId() == null) {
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
        String targetTagId = request.getTagId().trim();
        if (targetTagId.isEmpty()) {
            return false;
        }
        String mode = request.getTagMode() == null ? "replace" : request.getTagMode().trim().toLowerCase();

        // 验证标签存在
        if (!"append".equals(mode) && !"remove".equals(mode) && !"replace".equals(mode)) {
            mode = "replace";
        }

        // 逐任务处理标签字符串
        List<PersonalTask> tasks = personalTaskService.listByIds(ids);
        boolean allOk = true;
        for (PersonalTask task : tasks) {
            String newTagIdStr = computeNewTagId(task.getTagId(), targetTagId, mode);
            boolean ok = personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, task.getPtId())
                    .set(PersonalTask::getTagId, newTagIdStr)
                    .set(PersonalTask::getUpdatedTime, new Date())
                    .update();
            if (!ok) allOk = false;
        }
        return allOk;
    }

    /**
     * 根据当前标签串、目标标签和操作模式计算新的标签串。
     */
    private String computeNewTagId(String currentTagIdStr, String targetTagId, String mode) {
        List<String> current = java.util.Arrays.stream(currentTagIdStr == null ? new String[0] : currentTagIdStr.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        if ("replace".equals(mode)) {
            return targetTagId;
        } else if ("remove".equals(mode)) {
            List<String> remaining = new java.util.ArrayList<>();
            for (String t : current) {
                if (!t.equals(targetTagId)) remaining.add(t);
            }
            return String.join(",", remaining);
        } else {
            // append
            for (String t : current) {
                if (t.equals(targetTagId)) {
                    // 已存在，返回原串不变（保持顺序）
                    return currentTagIdStr == null || currentTagIdStr.isEmpty() ? targetTagId : currentTagIdStr;
                }
            }
            // 不存在，追加到末尾
            return (currentTagIdStr == null || currentTagIdStr.isEmpty())
                    ? targetTagId
                    : currentTagIdStr + "," + targetTagId;
        }
    }

    /**
     * 批量清空标签：将所有选中任务的 tagId 置为 null。
     */
    @PutMapping("/batch/tag/clear")
    public boolean batchClearTag(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()) {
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
                .set(PersonalTask::getTagId, null)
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
     * 所有「视为已完成」（is_history=1）且非「已归档」的未删除状态下，
     * 完成时间（进入该状态时写入的归档时间，缺失时用更新时间兜底）早于今天的任务，第二天自动归档。
     * 归档时间保持完成时间不变，保证历史回看的排序稳定。
     */
    private void autoArchiveCompletedTasks() {
        LocalDate today = LocalDate.now();
        List<PersonalTask> doneTasks = personalTaskService.lambdaQuery()
                .inSql(PersonalTask::getPtStatusId,
                        "SELECT pt_status_id FROM pt_status WHERE delete_status = 0 AND is_history = 1 AND pt_status_id <> '"
                                + STATUS_ARCHIVED_ID + "'")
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
     * 排序为手动排序值优先 → 优先级排序值升序 → 创建时间降序 → 更新时间降序，均由数据库完成。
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
