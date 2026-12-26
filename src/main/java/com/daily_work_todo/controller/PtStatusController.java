package com.daily_work_todo.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 任务状态表(PtStatus)表控制层
 *
 * @author makejava
 * @since 2026-11-07 22:45:31
 */
@RestController
@RequestMapping("/ptStatus")
public class PtStatusController {

    /**
     * 系统预置状态 ID：归档、恢复、周期生成等逻辑硬编码依赖这些 ID，
     * 删除会直接破坏功能；「视为已完成」变更会改变存量任务的完成时间与通知行为，因此禁止改动
     */
    private static final Set<String> PROTECTED_STATUS_IDS =
            Set.of("status_todo", "status_done", "status_archived");

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private PersonalTaskService personalTaskService;

    /**
     * 新增任务状态
     */
    @PostMapping
    public boolean save(@RequestBody PtStatus ptStatus) {
        // 新增时删除状态默认为 0（未删除）
        ptStatus.setDeleteStatus(0);
        validateHistoryNotDefault(null, ptStatus.getIsHistory(), ptStatus.getPtStatusOrder());
        return ptStatusService.save(ptStatus);
    }

    /**
     * 根据主键删除任务状态（软删除：将 deleteStatus 置为 1）
     */
    @DeleteMapping("/{id}")
    public boolean removeById(@PathVariable("id") String id) {
        if (PROTECTED_STATUS_IDS.contains(id)) {
            throw new IllegalArgumentException("系统预置状态不允许删除");
        }
        PtStatus ptStatus = new PtStatus();
        ptStatus.setPtStatusId(id);
        ptStatus.setDeleteStatus(1);
        return ptStatusService.updateById(ptStatus);
    }

    /**
     * 根据主键更新任务状态
     */
    @PutMapping
    public boolean updateById(@RequestBody PtStatus ptStatus) {
        if (ptStatus.getPtStatusId() == null) return false;
        PtStatus current = ptStatusService.getById(ptStatus.getPtStatusId());
        if (current == null) return false;
        // 请求未携带的字段保持原值，校验按更新后的最终状态判断
        Integer nextIsHistory = ptStatus.getIsHistory() != null ? ptStatus.getIsHistory() : current.getIsHistory();
        Integer nextOrder = ptStatus.getPtStatusOrder() != null ? ptStatus.getPtStatusOrder() : current.getPtStatusOrder();
        // 系统预置状态允许改名称与排序，但不允许改「视为已完成」：
        // 例如把待办标记为历史，会让此后新建的任务立即带归档时间并从看板消失
        if (PROTECTED_STATUS_IDS.contains(ptStatus.getPtStatusId())
                && !Objects.equals(nextIsHistory, current.getIsHistory())) {
            throw new IllegalArgumentException("系统预置状态的「视为已完成」不可修改");
        }
        validateHistoryNotDefault(ptStatus.getPtStatusId(), nextIsHistory, nextOrder);
        return ptStatusService.updateById(ptStatus);
    }

    /**
     * 排序最小的未删除状态会成为新建任务的默认状态；
     * 若它同时开启「视为已完成」，新建任务会立即带上完成时间并被计入完成率，因此禁止这种组合
     */
    private void validateHistoryNotDefault(String selfId, Integer isHistory, Integer order) {
        if (!Integer.valueOf(1).equals(isHistory)) return;
        PtStatus minOther;
        if (selfId == null) {
            minOther = ptStatusService.lambdaQuery()
                    .eq(PtStatus::getDeleteStatus, 0)
                    .orderByAsc(PtStatus::getPtStatusOrder)
                    .last("LIMIT 1")
                    .one();
        } else {
            minOther = ptStatusService.lambdaQuery()
                    .eq(PtStatus::getDeleteStatus, 0)
                    .ne(PtStatus::getPtStatusId, selfId)
                    .orderByAsc(PtStatus::getPtStatusOrder)
                    .last("LIMIT 1")
                    .one();
        }
        Integer minOrder = minOther == null ? null : minOther.getPtStatusOrder();
        // 排序值缺失时按数据库 NULL 排最前处理，同样视为默认状态
        if (minOrder == null || order == null || order <= minOrder) {
            throw new IllegalArgumentException("排序最小的状态是新建任务的默认状态，不能开启「视为已完成」，请先调整排序");
        }
    }

    /**
     * 根据主键查询任务状态
     */
    @GetMapping("/{id}")
    public PtStatus getById(@PathVariable("id") String id) {
        return ptStatusService.getById(id);
    }

    /**
     * 查询指定状态下的任务数量，供前端在删除或修改「视为已完成」前展示影响范围
     */
    @GetMapping("/{id}/impact")
    public Map<String, Object> impact(@PathVariable("id") String id) {
        long taskCount = personalTaskService.lambdaQuery()
                .eq(PersonalTask::getPtStatusId, id)
                .count();
        return Map.<String, Object>of("taskCount", taskCount);
    }

    /**
     * 查询全部任务状态（仅查询 deleteStatus 为 0 的数据）
     */
    @GetMapping("/list")
    public List<PtStatus> list() {
        return ptStatusService.lambdaQuery()
                .eq(PtStatus::getDeleteStatus, 0)
                .orderByAsc(PtStatus::getPtStatusOrder)
                .list();
    }
}
