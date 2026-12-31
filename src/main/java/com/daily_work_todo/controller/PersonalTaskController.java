package com.daily_work_todo.controller;

import com.daily_work_todo.dto.BatchTaskRequest;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.dto.RestoreTaskRequest;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.Prioritys;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.entity.Tags;
import com.daily_work_todo.service.AutoArchiveCoordinator;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PrioritysService;
import com.daily_work_todo.service.PtStatusService;
import com.daily_work_todo.service.TagsService;
import com.daily_work_todo.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    /** personal_task.tag_id 列宽上限，append 拼接需在此范围内 */
    private static final int MAX_TAG_ID_LENGTH = 255;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private PrioritysService prioritysService;

    @Autowired
    private TagsService tagsService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AutoArchiveCoordinator autoArchiveCoordinator;

    /**
     * 新增个人任务
     */
    @PostMapping
    public boolean save(@RequestBody PersonalTask personalTask) {
        // 新建任务若设置了截止日期，必须严格晚于当前时间
        validateFutureDeadline(personalTask.getDeadlineTime());
        // 标题必填，避免产生无标题任务
        validateTitleRequired(personalTask.getTitle());
        // 若显式传入状态，必须存在且未删除
        validateStatusExists(personalTask.getPtStatusId());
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
    @Transactional(rollbackFor = Exception.class)
    public boolean removeById(@PathVariable("id") String id) {
        if (personalTaskService.getById(id) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务不存在或已被删除");
        }
        boolean removed = personalTaskService.removeById(id);
        if (!removed) {
            throw new IllegalStateException("删除任务失败：任务可能已被并发删除，请刷新后重试");
        }
        // 任务物理删除后其截止类提醒必然失效，删除避免脏未读通知残留
        notificationService.clearDeadlineNotifications(id);
        return true;
    }

    /**
     * 根据主键更新个人任务
     * 状态变更时维护归档时间：进入历史状态写入当前时间，离开历史状态置空，历史状态之间流转保持不变
     * 截止日期置空需显式提交 clearDeadline=true（MyBatis-Plus 默认忽略 null 字段）
     */
    @PutMapping
    @Transactional(rollbackFor = Exception.class)
    public boolean updateById(@RequestBody PersonalTask personalTask) {
        personalTask.setUpdatedTime(new Date());
        // 携带标题时（完整保存）不允许为空；仅传 ptId+ptStatusId 的拖拽更新不带 title，保持原值
        if (personalTask.getTitle() != null) {
            validateTitleRequired(personalTask.getTitle());
        }
        // 状态变更时再校验目标状态有效性（见下方 old 比较），兼容存量任务编辑其他字段
        String clearArchivedForId = null;
        String movedTaskId = null;
        boolean enteredHistory = false;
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
                // 仅当状态真正发生变更时才校验目标状态有效性，兼容存量任务继续编辑其他字段
                validateStatusExists(personalTask.getPtStatusId());
                boolean newIsHistory = isHistoryStatus(personalTask.getPtStatusId());
                boolean oldIsHistory = old.getPtStatusId() != null && isHistoryStatus(old.getPtStatusId());
                if (newIsHistory && !oldIsHistory) {
                    // 首次进入历史状态：写入归档时间
                    personalTask.setArchivedTime(new Date());
                    enteredHistory = true;
                } else if (!newIsHistory && oldIsHistory) {
                    // 离开历史状态：需在 update 后显式置空（MyBatis-Plus 默认忽略 null 字段）
                    clearArchivedForId = personalTask.getPtId();
                }
                // 历史状态之间流转：不设置 archivedTime，updateById 忽略 null 以保留原值
                // 跨列移动后按目标列是否已有手动排序选择默认归位或按优先级插入
                movedTaskId = personalTask.getPtId();
            }
        }
        if (!personalTaskService.updateById(personalTask)) {
            // 首步更新未命中任何行：任务不存在或已删除，此时尚未产生中间态
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务不存在或已被删除");
        }
        // 以下步骤与首步更新处于同一事务：任一步失败即抛异常整体回滚，避免留下半新半旧的数据
        if (clearArchivedForId != null) {
            boolean archivedCleared = personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, clearArchivedForId)
                    .set(PersonalTask::getArchivedTime, null)
                    .update();
            if (!archivedCleared) {
                throw new IllegalStateException("更新任务失败：清空归档时间未生效，已回滚");
            }
        }
        if (movedTaskId != null) {
            placeMovedTasksByPriority(personalTask.getPtStatusId(), List.of(movedTaskId));
        }
        if (clearDeadline) {
            boolean deadlineCleared = personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, personalTask.getPtId())
                    .set(PersonalTask::getDeadlineTime, null)
                    .update();
            if (!deadlineCleared) {
                throw new IllegalStateException("更新任务失败：清空截止时间未生效，已回滚");
            }
        }
        if (deadlineChanged || enteredHistory) {
            // 截止时间变了或任务已完成，旧的临近截止/逾期通知均已失效：
            // 前者由下一轮扫描按新时间重算，后者不再产生提醒，删除避免脏未读通知残留
            notificationService.clearDeadlineNotifications(personalTask.getPtId());
        }
        return true;
    }

    /**
     * 列内手动排序：按 ptIds 的先后顺序重写该状态列内任务的排序值（从 1000 起按 1000 递增）。
     * 未出现在 ptIds 中的任务（如未加载的分页数据）保持原排序值，排在手动排序之后。
     * 仅对当前仍处于该状态的任务生效，避免拖拽期间状态被其他操作修改造成串列。
     */
    @PutMapping("/sort")
    @Transactional(rollbackFor = Exception.class)
    public boolean sortWithinColumn(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtStatusId() == null
                || request.getPtIds() == null || request.getPtIds().isEmpty()) {
            throw new IllegalArgumentException("缺少目标状态或待排序任务列表");
        }
        String statusId = request.getPtStatusId();
        List<String> ids = request.getPtIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要排序的任务");
        }
        rewriteColumnSort(statusId, ids);
        return true;
    }

    private void rewriteColumnSort(String statusId, List<String> ids) {
        Map<String, PersonalTask> taskMap = new HashMap<>();
        for (PersonalTask task : personalTaskService.listByIds(ids)) {
            taskMap.put(task.getPtId(), task);
        }
        int order = SORT_STEP;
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
                if (!ok) {
                    // 事务内抛异常回滚，避免留下半新半旧的排序值
                    throw new IllegalStateException("列内排序失败：任务可能已被并发修改，请刷新后重试");
                }
            }
            order += SORT_STEP;
        }
    }

    /**
     * 跨列移动后的归位（支持一次移动多个任务）：目标列没有手动排序时清空排序值，按默认规则展示；
     * 已有手动排序时，把移入任务按同一比较器排序后逐个插到首个更低优先级任务之前。
     * 整列数据只读一次、排序值只重写一次，避免逐任务重复读写整列（原实现为 O(n²)）。
     */
    private void placeMovedTasksByPriority(String statusId, List<String> movedTaskIds) {
        if (movedTaskIds == null || movedTaskIds.isEmpty()) {
            return;
        }
        Set<String> movedIds = new HashSet<>(movedTaskIds);
        List<PersonalTask> targetTasks = new ArrayList<>(personalTaskService.lambdaQuery()
                .eq(PersonalTask::getPtStatusId, statusId)
                .list());
        Map<String, PersonalTask> movedMap = new HashMap<>();
        List<PersonalTask> existingTasks = new ArrayList<>();
        for (PersonalTask task : targetTasks) {
            if (movedIds.contains(task.getPtId())) {
                movedMap.put(task.getPtId(), task);
            } else {
                existingTasks.add(task);
            }
        }
        if (movedMap.size() != movedIds.size()) {
            throw new IllegalStateException("跨列移动归位失败：任务状态与目标列不一致，请刷新后重试");
        }

        // 判断目标列是否已有手动排序时只看移入前的任务，与单条移动的判定口径一致
        boolean hasManualSort = existingTasks.stream().anyMatch(task -> task.getSortOrder() != null);
        if (!hasManualSort) {
            List<String> toClear = movedTaskIds.stream()
                    .filter(id -> movedMap.get(id).getSortOrder() != null)
                    .collect(Collectors.toList());
            if (toClear.isEmpty()) {
                return;
            }
            boolean cleared = personalTaskService.lambdaUpdate()
                    .in(PersonalTask::getPtId, toClear)
                    .set(PersonalTask::getSortOrder, null)
                    .update();
            if (!cleared) {
                throw new IllegalStateException("跨列移动归位失败：清空原排序值未生效，已回滚");
            }
            return;
        }

        Map<String, Integer> priorityOrders = new HashMap<>();
        for (Prioritys priority : prioritysService.list()) {
            priorityOrders.put(priority.getPriorityId(), priority.getPriorityOrder());
        }
        // 与看板 SQL 使用相同的现有任务顺序，避免插入后其他任务的位置发生变化
        Comparator<PersonalTask> boardOrder = Comparator
                .comparingInt((PersonalTask task) -> task.getSortOrder() == null ? 1 : 0)
                .thenComparing(PersonalTask::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(task -> priorityOrderOf(task, priorityOrders))
                .thenComparing(PersonalTask::getCreatedTme,
                        Comparator.nullsLast(Comparator.<Date>reverseOrder()))
                .thenComparing(PersonalTask::getUpdatedTime,
                        Comparator.nullsLast(Comparator.<Date>reverseOrder()))
                .thenComparing(PersonalTask::getPtId);
        existingTasks.sort(boardOrder);
        List<PersonalTask> movedTasks = new ArrayList<>(movedMap.values());
        movedTasks.sort(boardOrder);

        for (PersonalTask moved : movedTasks) {
            int movedPriority = priorityOrderOf(moved, priorityOrders);
            int insertIndex = 0;
            while (insertIndex < existingTasks.size()
                    && priorityOrderOf(existingTasks.get(insertIndex), priorityOrders) <= movedPriority) {
                insertIndex++;
            }
            existingTasks.add(insertIndex, moved);
        }
        rewriteColumnSort(statusId, existingTasks.stream()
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
    @Transactional(rollbackFor = Exception.class)
    public boolean restore(@RequestBody RestoreTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()
                || request.getPtStatusId() == null) {
            throw new IllegalArgumentException("请选择要恢复的任务与目标状态");
        }
        PtStatus target = ptStatusService.getById(request.getPtStatusId());
        if (target == null || Integer.valueOf(1).equals(target.getDeleteStatus())) {
            throw new IllegalArgumentException("目标状态不存在或已删除");
        }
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
            throw new IllegalArgumentException("请选择要恢复的任务");
        }
        // 先筛出真正处于已归档状态的任务，用于恢复后的跨列归位
        List<String> archivedIds = personalTaskService.lambdaQuery()
                .in(PersonalTask::getPtId, ids)
                .eq(PersonalTask::getPtStatusId, STATUS_ARCHIVED_ID)
                .list()
                .stream()
                .map(PersonalTask::getPtId)
                .collect(Collectors.toList());
        if (archivedIds.isEmpty()) {
            throw new IllegalStateException("选中任务已不处于已归档状态，请刷新后重试");
        }
        boolean restored = personalTaskService.lambdaUpdate()
                .in(PersonalTask::getPtId, archivedIds)
                // 仅恢复当前处于已归档状态的任务
                .eq(PersonalTask::getPtStatusId, STATUS_ARCHIVED_ID)
                .set(PersonalTask::getPtStatusId, target.getPtStatusId())
                .set(PersonalTask::getArchivedTime, null)
                .set(PersonalTask::getUpdatedTime, new Date())
                .update();
        if (!restored) {
            throw new IllegalStateException("恢复任务失败：任务状态可能已被并发修改，请刷新后重试");
        }
        // 恢复到不同列时按目标列归位规则处理排序值，避免旧列 sort_order 带入新列
        List<String> movedIds = personalTaskService.lambdaQuery()
                .in(PersonalTask::getPtId, archivedIds)
                .eq(PersonalTask::getPtStatusId, target.getPtStatusId())
                .list()
                .stream()
                .map(PersonalTask::getPtId)
                .collect(Collectors.toList());
        if (!movedIds.isEmpty()) {
            placeMovedTasksByPriority(target.getPtStatusId(), movedIds);
        }
        return true;
    }

    /**
     * 批量删除任务（物理删除，不可恢复）。
     */
    @DeleteMapping("/batch")
    @Transactional(rollbackFor = Exception.class)
    public boolean batchDelete(@RequestBody List<String> ptIds) {
        if (ptIds == null || ptIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要删除的任务");
        }
        List<String> ids = ptIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要删除的任务");
        }
        boolean removed = personalTaskService.removeByIds(ids);
        if (!removed) {
            throw new IllegalStateException("批量删除失败：任务可能已被并发删除，请刷新后重试");
        }
        // 批量删除后同步回收这些任务的截止类提醒
        notificationService.clearDeadlineNotifications(ids);
        return true;
    }

    /**
     * 批量修改任务状态。
     * 状态变更时维护归档时间：进入历史状态写入当前时间，离开历史状态置空。
     */
    @PutMapping("/batch/status")
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdateStatus(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()
                || request.getPtStatusId() == null) {
            throw new IllegalArgumentException("请选择要修改的任务与目标状态");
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
            throw new IllegalArgumentException("请选择要修改的任务");
        }
        // 逐任务处理：需要根据旧状态决定归档时间的处理方式
        List<PersonalTask> tasks = personalTaskService.listByIds(ids);
        // 离开历史状态的任务需显式清空归档时间：updateById 忽略 null 字段，收集后统一批量置空
        List<String> clearArchivedIds = new ArrayList<>();
        // 本次移动的任务收集后统一归位，避免逐任务重复读写整列（O(n²)）
        List<String> movedIds = new ArrayList<>();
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
            if (!personalTaskService.updateById(update)) {
                throw new IllegalStateException("批量修改状态失败：任务可能已被删除，已回滚");
            }
            movedIds.add(task.getPtId());
        }
        // 与单条跨列拖拽一致：默认归位或按优先级插入已有手动顺序，整列只重排一次
        placeMovedTasksByPriority(target.getPtStatusId(), movedIds);
        if (!clearArchivedIds.isEmpty()) {
            boolean cleared = personalTaskService.lambdaUpdate()
                    .in(PersonalTask::getPtId, clearArchivedIds)
                    .set(PersonalTask::getArchivedTime, null)
                    .update();
            if (!cleared) {
                throw new IllegalStateException("批量修改状态失败：清空归档时间未生效，已回滚");
            }
        }
        return true;
    }

    /**
     * 批量修改任务优先级。priorityId 可传 null 表示清除优先级。
     */
    @PutMapping("/batch/priority")
    public boolean batchUpdatePriority(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()) {
            throw new IllegalArgumentException("请选择要修改的任务");
        }
        List<String> ids = request.getPtIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要修改的任务");
        }
        String priorityId = request.getPriorityId();
        // 空字符串视为清除优先级
        if (priorityId != null && priorityId.isEmpty()) priorityId = null;
        // 非空优先级必须存在且未删除，避免写入孤儿引用
        validatePriorityExists(priorityId);
        boolean updated = personalTaskService.lambdaUpdate()
                .in(PersonalTask::getPtId, ids)
                .set(PersonalTask::getPriorityId, priorityId)
                .set(PersonalTask::getUpdatedTime, new Date())
                .update();
        if (!updated) {
            throw new IllegalStateException("批量修改优先级失败：任务可能已被删除，请刷新后重试");
        }
        return true;
    }

    /**
     * 批量修改任务标签。
     * tagMode: replace（整体替换）、append（追加，避免重复）、remove（移除）。
     * 未传 tagMode 时默认为 replace。
     */
    @PutMapping("/batch/tag")
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdateTag(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()
                || request.getTagId() == null) {
            throw new IllegalArgumentException("请选择任务与目标标签");
        }
        List<String> ids = request.getPtIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要修改标签的任务");
        }
        String targetTagId = request.getTagId().trim();
        if (targetTagId.isEmpty()) {
            throw new IllegalArgumentException("目标标签不能为空");
        }
        // 目标标签必须存在且未删除，避免写入孤儿引用
        validateTagExists(targetTagId);
        String mode = request.getTagMode() == null ? "replace" : request.getTagMode().trim().toLowerCase();

        // 非法模式归一化为 replace
        if (!"append".equals(mode) && !"remove".equals(mode) && !"replace".equals(mode)) {
            mode = "replace";
        }

        // 逐任务处理标签字符串
        List<PersonalTask> tasks = personalTaskService.listByIds(ids);
        for (PersonalTask task : tasks) {
            String newTagIdStr = computeNewTagId(task.getTagId(), targetTagId, mode);
            boolean ok = personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtId, task.getPtId())
                    .set(PersonalTask::getTagId, newTagIdStr)
                    .set(PersonalTask::getUpdatedTime, new Date())
                    .update();
            if (!ok) {
                throw new IllegalStateException("批量修改标签失败：任务可能已被删除，已回滚");
            }
        }
        return true;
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
            String appended = (currentTagIdStr == null || currentTagIdStr.isEmpty())
                    ? targetTagId
                    : currentTagIdStr + "," + targetTagId;
            // 拼接结果不得超过 tag_id 列宽：严格模式会报错，非严格模式将静默截断出半个 id
            if (appended.length() > MAX_TAG_ID_LENGTH) {
                throw new IllegalArgumentException("任务标签数量已达上限，无法继续追加");
            }
            return appended;
        }
    }

    /** 标题必填校验，空白标题一律拒绝 */
    private void validateTitleRequired(String title) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("任务标题不能为空");
        }
    }

    /** 状态必须存在且未删除 */
    private void validateStatusExists(String statusId) {
        if (statusId == null) {
            return;
        }
        PtStatus status = ptStatusService.getById(statusId);
        if (status == null || Integer.valueOf(1).equals(status.getDeleteStatus())) {
            throw new IllegalArgumentException("任务状态不存在或已删除");
        }
    }

    /** 优先级必须存在且未删除 */
    private void validatePriorityExists(String priorityId) {
        if (priorityId == null) {
            return;
        }
        Prioritys priority = prioritysService.getById(priorityId);
        if (priority == null || Integer.valueOf(1).equals(priority.getDeleteStatus())) {
            throw new IllegalArgumentException("优先级不存在或已删除");
        }
    }

    /** 标签必须存在且未删除 */
    private void validateTagExists(String tagId) {
        if (tagId == null) {
            return;
        }
        Tags tag = tagsService.getById(tagId);
        if (tag == null || Integer.valueOf(1).equals(tag.getDeleteStatus())) {
            throw new IllegalArgumentException("标签不存在或已删除");
        }
    }

    /**
     * 批量清空标签：将所有选中任务的 tagId 置为 null。
     */
    @PutMapping("/batch/tag/clear")
    public boolean batchClearTag(@RequestBody BatchTaskRequest request) {
        if (request == null || request.getPtIds() == null || request.getPtIds().isEmpty()) {
            throw new IllegalArgumentException("请选择要清空标签的任务");
        }
        List<String> ids = request.getPtIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要清空标签的任务");
        }
        boolean updated = personalTaskService.lambdaUpdate()
                .in(PersonalTask::getPtId, ids)
                .set(PersonalTask::getTagId, null)
                .set(PersonalTask::getUpdatedTime, new Date())
                .update();
        if (!updated) {
            throw new IllegalStateException("批量清空标签失败：任务可能已被删除，请刷新后重试");
        }
        return true;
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
     * 按 id 查询任务详情：任务不存在或已删除时返回 404 + 可读提示，
     * 避免以 200 空响应体返回导致前端 JSON 解析失败
     */
    @GetMapping("/{id}")
    public PersonalTask getById(@PathVariable("id") String id) {
        PersonalTask task = personalTaskService.getById(id);
        if (task == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务不存在或已被删除");
        }
        return task;
    }

    /**
     * 分页查询看板任务：排除已归档，支持关键字、优先级、标签、状态与未分类筛选。
     * 排序为手动排序值优先 → 优先级排序值升序 → 创建时间降序 → 更新时间降序，均由数据库完成。
     */
    @GetMapping("/page")
    public PageResult<PersonalTask> page(PersonalTaskQuery query) {
        // 往日已完成的任务先自动归档（读接口内节流，避免多列并发重复扫描），看板不再展示
        autoArchiveCoordinator.archiveIfDue();
        return personalTaskService.pageBoardTasks(query);
    }

    /**
     * 分页查询历史任务：仅状态为「已归档」的任务。
     * 支持关键字、优先级、标签、归档时间筛选；筛选与排序均由数据库完成。
     * 排序：归档时间降序（空值排最后）→ 创建时间降序 → 更新时间降序。
     */
    @GetMapping("/history")
    public PageResult<PersonalTask> history(PersonalTaskQuery query) {
        // 往日已完成的任务先自动归档（读接口内节流）
        autoArchiveCoordinator.archiveIfDue();
        return personalTaskService.pageHistoryTasks(query);
    }
}
