package com.daily_work_todo.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.LinkedHashMap;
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

    /** 预置「已完成」状态：删除自定义「视为已完成」状态时，其任务默认迁移到这里 */
    private static final String STATUS_DONE_ID = "status_done";

    /** 预置「已归档」状态：迁移目标不允许是它，避免任务被直接推进历史 */
    private static final String STATUS_ARCHIVED_ID = "status_archived";

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private PersonalTaskService personalTaskService;

    /**
     * 新增任务状态。
     * 名称与字典表唯一约束一致（含已软删除行），因此先按名称回查：
     * 命中未删除行视为重名直接拒绝；命中已软删除行则恢复该行（ID 不变，历史任务的引用自动重新生效），
     * 避免删除状态后同名状态永久不可重建。恢复后可能重新成为「排序最小」的默认状态，故校验不变量后再写库。
     */
    @PostMapping
    public boolean save(@RequestBody PtStatus ptStatus) {
        String name = trimName(ptStatus.getPtStatusName());
        if (name.isEmpty()) {
            throw new IllegalArgumentException("任务状态名称不能为空");
        }
        PtStatus existing = ptStatusService.lambdaQuery().eq(PtStatus::getPtStatusName, name).one();
        if (existing != null && !Integer.valueOf(1).equals(existing.getDeleteStatus())) {
            throw new IllegalArgumentException("任务状态名称「" + name + "」已存在");
        }
        ptStatus.setPtStatusName(name);
        // 新增/恢复时删除状态统一置为 0（未删除）
        ptStatus.setDeleteStatus(0);
        if (existing != null) {
            // 恢复沿用原行的排序与「视为已完成」，避免请求未携带时校验按 null 处理而漏掉不变量
            ptStatus.setPtStatusId(existing.getPtStatusId());
            if (ptStatus.getPtStatusOrder() == null) {
                ptStatus.setPtStatusOrder(existing.getPtStatusOrder());
            }
            if (ptStatus.getIsHistory() == null) {
                ptStatus.setIsHistory(existing.getIsHistory());
            }
        }
        ptStatusService.validateDefaultStatusNotHistory(ptStatus, null);
        if (existing == null) {
            return ptStatusService.save(ptStatus);
        }
        if (!ptStatusService.updateById(ptStatus)) {
            throw new IllegalStateException("恢复任务状态失败：状态可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键删除任务状态（软删除：将 deleteStatus 置为 1）
     * 删除会让下一个状态成为新建任务的默认状态，因此同样需要校验不变量。
     * 该状态下仍有任务时先迁移再删除，避免任务引用失效后滞留在看板「未分类」列：
     * 迁移目标默认按来源语义推导（「视为已完成」→ 预置「已完成」，否则 → 新的默认状态），
     * 也可用 migrateTo 显式指定；迁移与软删除在同一事务内，任一步失败整体回滚。
     */
    @DeleteMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    public boolean removeById(@PathVariable("id") String id,
                              @RequestParam(value = "migrateTo", required = false) String migrateTo) {
        if (PROTECTED_STATUS_IDS.contains(id)) {
            throw new IllegalArgumentException("系统预置状态不允许删除");
        }
        PtStatus source = ptStatusService.getById(id);
        if (source == null || Integer.valueOf(1).equals(source.getDeleteStatus())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务状态不存在或已被删除");
        }
        ptStatusService.validateDefaultStatusNotHistory(null, id);
        long taskCount = personalTaskService.lambdaQuery()
                .eq(PersonalTask::getPtStatusId, id)
                .count();
        if (taskCount > 0) {
            PtStatus target = resolveMigrateTarget(source, migrateTo, taskCount);
            // 单条集合更新完成迁移：清空排序列值，让任务在目标列按默认规则归位
            boolean migrated = personalTaskService.lambdaUpdate()
                    .eq(PersonalTask::getPtStatusId, id)
                    .set(PersonalTask::getPtStatusId, target.getPtStatusId())
                    .set(PersonalTask::getUpdatedTime, new Date())
                    .set(PersonalTask::getSortOrder, null)
                    .update();
            if (!migrated) {
                throw new IllegalStateException("删除任务状态失败：任务迁移未生效，已回滚");
            }
        }
        PtStatus ptStatus = new PtStatus();
        ptStatus.setPtStatusId(id);
        ptStatus.setDeleteStatus(1);
        if (!ptStatusService.updateById(ptStatus)) {
            throw new IllegalStateException("删除任务状态失败：状态可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键更新任务状态
     */
    @PutMapping
    public boolean updateById(@RequestBody PtStatus ptStatus) {
        if (ptStatus.getPtStatusId() == null) {
            throw new IllegalArgumentException("缺少任务状态 ID");
        }
        PtStatus current = ptStatusService.getById(ptStatus.getPtStatusId());
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务状态不存在或已被删除");
        }
        // 改名同样受唯一约束（含已软删除行）限制，先给出可读提示，避免只拿到数据库约束的通用报错
        if (ptStatus.getPtStatusName() != null) {
            String name = trimName(ptStatus.getPtStatusName());
            if (name.isEmpty()) {
                throw new IllegalArgumentException("任务状态名称不能为空");
            }
            ptStatus.setPtStatusName(name);
            PtStatus sameName = ptStatusService.lambdaQuery().eq(PtStatus::getPtStatusName, name).one();
            if (sameName != null && !sameName.getPtStatusId().equals(ptStatus.getPtStatusId())) {
                throw new IllegalArgumentException(Integer.valueOf(1).equals(sameName.getDeleteStatus())
                        ? "任务状态名称「" + name + "」已被已删除的同名状态占用，请更换名称"
                        : "任务状态名称「" + name + "」已存在");
            }
        }
        // 请求未携带的字段保持原值，校验按更新后的最终状态判断
        Integer nextIsHistory = ptStatus.getIsHistory() != null ? ptStatus.getIsHistory() : current.getIsHistory();
        // 系统预置状态允许改名称与排序，但不允许改「视为已完成」：
        // 例如把待办标记为历史，会让此后新建的任务立即带归档时间并从看板消失
        if (PROTECTED_STATUS_IDS.contains(ptStatus.getPtStatusId())
                && !Objects.equals(nextIsHistory, current.getIsHistory())) {
            throw new IllegalArgumentException("系统预置状态的「视为已完成」不可修改");
        }
        // 改排序同样可能把别的历史状态顶到最小，因此按变更生效后的全量状态校验不变量
        ptStatusService.validateDefaultStatusNotHistory(ptStatus, null);
        if (!ptStatusService.updateById(ptStatus)) {
            throw new IllegalStateException("更新任务状态失败：状态可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键查询任务状态
     */
    @GetMapping("/{id}")
    public PtStatus getById(@PathVariable("id") String id) {
        PtStatus ptStatus = ptStatusService.getById(id);
        if (ptStatus == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务状态不存在或已被删除");
        }
        return ptStatus;
    }

    /**
     * 查询指定状态下的任务数量与默认迁移目标，供前端在删除或修改「视为已完成」前展示影响范围
     */
    @GetMapping("/{id}/impact")
    public Map<String, Object> impact(@PathVariable("id") String id) {
        PtStatus source = ptStatusService.getById(id);
        if (source == null || Integer.valueOf(1).equals(source.getDeleteStatus())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任务状态不存在或已被删除");
        }
        long taskCount = personalTaskService.lambdaQuery()
                .eq(PersonalTask::getPtStatusId, id)
                .count();
        PtStatus suggested = null;
        if (taskCount > 0) {
            try {
                suggested = resolveMigrateTarget(source, null, taskCount);
            } catch (IllegalArgumentException ignored) {
                // 推导不出迁移目标时只返回数量，具体错误由删除接口给出
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("taskCount", taskCount);
        result.put("suggestedTargetId", suggested == null ? null : suggested.getPtStatusId());
        result.put("suggestedTargetName", suggested == null ? null : suggested.getPtStatusName());
        return result;
    }

    /**
     * 解析任务迁移目标：显式 migrateTo 优先，否则按被删状态的语义推导。
     * 只允许同类迁移（is_history 一致）：已完成任务不会被改回未完成，未完成任务也不会被直接标记完成。
     */
    private PtStatus resolveMigrateTarget(PtStatus source, String migrateTo, long taskCount) {
        boolean sourceIsHistory = isHistory(source);
        if (migrateTo != null && !migrateTo.isBlank()) {
            String targetId = migrateTo.trim();
            if (targetId.equals(source.getPtStatusId())) {
                throw new IllegalArgumentException("迁移目标不能是被删除的状态本身");
            }
            PtStatus target = ptStatusService.getById(targetId);
            if (target == null || Integer.valueOf(1).equals(target.getDeleteStatus())) {
                throw new IllegalArgumentException("迁移目标状态不存在或已被删除");
            }
            if (STATUS_ARCHIVED_ID.equals(target.getPtStatusId())) {
                throw new IllegalArgumentException("迁移目标不能是「已归档」状态，请选择其他状态");
            }
            if (isHistory(target) != sourceIsHistory) {
                throw new IllegalArgumentException(sourceIsHistory
                        ? "迁移目标必须同样是「视为已完成」状态，避免已完成任务被重新算作未完成"
                        : "迁移目标不能是「视为已完成」状态，避免未完成任务被直接标记为完成");
            }
            return target;
        }
        PtStatus target = sourceIsHistory ? defaultHistoryStatus(source) : defaultStatus(source);
        if (target == null) {
            throw new IllegalArgumentException("该状态下还有 " + taskCount
                    + " 个任务，请通过 migrateTo 指定迁移目标状态后再删除");
        }
        return target;
    }

    /**
     * 「视为已完成」状态被删时迁移到预置「已完成」；预置状态不可用时退回排序最前的同类状态
     */
    private PtStatus defaultHistoryStatus(PtStatus source) {
        PtStatus done = ptStatusService.getById(STATUS_DONE_ID);
        if (done != null && !Integer.valueOf(1).equals(done.getDeleteStatus()) && isHistory(done)) {
            return done;
        }
        return ptStatusService.lambdaQuery()
                .eq(PtStatus::getDeleteStatus, 0)
                .eq(PtStatus::getIsHistory, 1)
                .ne(PtStatus::getPtStatusId, STATUS_ARCHIVED_ID)
                .ne(PtStatus::getPtStatusId, source.getPtStatusId())
                .orderByAsc(PtStatus::getPtStatusOrder)
                .last("LIMIT 1")
                .one();
    }

    /**
     * 普通状态被删时迁移到新的默认状态（排序最小的未删除状态，不变量保证它不是「视为已完成」）
     */
    private PtStatus defaultStatus(PtStatus source) {
        return ptStatusService.lambdaQuery()
                .eq(PtStatus::getDeleteStatus, 0)
                .ne(PtStatus::getPtStatusId, source.getPtStatusId())
                .orderByAsc(PtStatus::getPtStatusOrder)
                .last("LIMIT 1")
                .one();
    }

    private boolean isHistory(PtStatus status) {
        return Integer.valueOf(1).equals(status.getIsHistory());
    }

    /** 名称去首尾空白：与导入按名称匹配字典的口径一致 */
    private static String trimName(String name) {
        return name == null ? "" : name.trim();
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
