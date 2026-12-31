package com.daily_work_todo.controller;

import com.daily_work_todo.common.CronExpressionUtils;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PeriodicTaskQuery;
import com.daily_work_todo.entity.PeriodicTask;
import com.daily_work_todo.service.PeriodicTaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 周期任务规则表(PeriodicTask)表控制层
 */
@RestController
@RequestMapping("/periodicTask")
public class PeriodicTaskController {

    private static final String CYCLE_DAILY = "DAILY";
    private static final String CYCLE_WEEKLY = "WEEKLY";
    private static final String CYCLE_MONTHLY = "MONTHLY";
    private static final String CYCLE_CRON = "CRON";
    private static final Set<String> CYCLE_TYPES = Set.of(CYCLE_DAILY, CYCLE_WEEKLY, CYCLE_MONTHLY, CYCLE_CRON);

    @Autowired
    private PeriodicTaskService periodicTaskService;

    /**
     * 新增周期任务规则
     */
    @PostMapping
    public boolean save(@RequestBody PeriodicTask rule) {
        normalize(rule);
        validateOrThrow(rule);
        Date now = new Date();
        rule.setPeriodicTaskId(UUID.randomUUID().toString().replace("-", ""));
        rule.setEnableStatus(1);
        rule.setDeleteStatus(0);
        rule.setLastGenerateDate(null);
        rule.setLastGenerateTaskId(null);
        rule.setLastFailDate(null);
        rule.setCreatedTime(now);
        rule.setUpdatedTime(now);
        if (!periodicTaskService.save(rule)) {
            throw new IllegalStateException("周期任务规则保存失败，请稍后重试");
        }
        // 仅补生成本次新建的规则：单条规则写入不触发全库扫描，避免页面等待随规则总数增长
        periodicTaskService.generatePending(rule.getPeriodicTaskId());
        return true;
    }

    /**
     * 根据主键更新周期任务规则（仅更新规则本身，不影响已生成任务）
     */
    @PutMapping
    public boolean updateById(@RequestBody PeriodicTask rule) {
        if (rule.getPeriodicTaskId() == null || rule.getPeriodicTaskId().isBlank()) {
            throw new IllegalArgumentException("缺少周期任务规则 ID");
        }
        normalize(rule);
        validateOrThrow(rule);
        PeriodicTask existing = periodicTaskService.getById(rule.getPeriodicTaskId());
        if (existing == null || existing.getDeleteStatus() == null || existing.getDeleteStatus() != 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "周期任务规则不存在或已被删除");
        }
        // 旧失败期已不属于新周期定义时清空失败标记，避免 retry 去重试旧计划日期、补生成起点被回退到旧失败日；
        // 若该日期在新定义下仍是到期日则保留，让随后的补生成把它补上，避免失败期被静默丢弃
        LocalDate failDate = existing.getLastFailDate();
        LocalDate lastFailDate = failDate != null && !periodicTaskService.isDueDate(rule, failDate) ? null : failDate;
        boolean ok = periodicTaskService.lambdaUpdate()
                .eq(PeriodicTask::getPeriodicTaskId, rule.getPeriodicTaskId())
                .set(PeriodicTask::getTitle, rule.getTitle())
                .set(PeriodicTask::getContent, rule.getContent())
                .set(PeriodicTask::getTagId, rule.getTagId())
                .set(PeriodicTask::getPriorityId, rule.getPriorityId())
                .set(PeriodicTask::getCycleType, rule.getCycleType())
                .set(PeriodicTask::getWeeklyDay, rule.getWeeklyDay())
                .set(PeriodicTask::getMonthlyDay, rule.getMonthlyDay())
                .set(PeriodicTask::getCronExpression, rule.getCronExpression())
                .set(PeriodicTask::getStartDate, rule.getStartDate())
                .set(PeriodicTask::getLastFailDate, lastFailDate)
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();
        if (!ok) {
            throw new IllegalStateException("周期任务规则更新失败：规则可能已被并发修改，请刷新后重试");
        }
        // 仅补生成本次修改的规则：新周期定义下新增的到期日由该规则自身补齐
        periodicTaskService.generatePending(rule.getPeriodicTaskId());
        return true;
    }

    /**
     * 根据主键删除周期任务规则（软删除，已生成任务保留）
     */
    @DeleteMapping("/{id}")
    public boolean removeById(@PathVariable("id") String id) {
        PeriodicTask existing = periodicTaskService.getById(id);
        if (existing == null || existing.getDeleteStatus() == null || existing.getDeleteStatus() != 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "周期任务规则不存在或已被删除");
        }
        boolean ok = periodicTaskService.lambdaUpdate()
                .eq(PeriodicTask::getPeriodicTaskId, id)
                .set(PeriodicTask::getDeleteStatus, 1)
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();
        if (!ok) {
            throw new IllegalStateException("删除周期任务规则失败：规则可能已被并发修改，请刷新后重试");
        }
        return true;
    }

    /**
     * 根据主键查询周期任务规则
     */
    @GetMapping("/{id}")
    public PeriodicTask getById(@PathVariable("id") String id) {
        PeriodicTask rule = periodicTaskService.getById(id);
        if (rule == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "周期任务规则不存在或已被删除");
        }
        periodicTaskService.fillPlanInfo(rule);
        return rule;
    }

    /**
     * 分页查询未删除的周期任务规则，支持关键字与启用状态筛选，按创建时间降序
     */
    @GetMapping("/page")
    public PageResult<PeriodicTask> page(PeriodicTaskQuery query) {
        return periodicTaskService.pageRules(query);
    }

    /**
     * 启用或停用周期任务规则
     */
    @PutMapping("/{id}/enable/{enable}")
    public boolean setEnable(@PathVariable("id") String id, @PathVariable("enable") int enable) {
        PeriodicTask existing = periodicTaskService.getById(id);
        if (existing == null || existing.getDeleteStatus() == null || existing.getDeleteStatus() != 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "周期任务规则不存在或已被删除");
        }
        boolean ok = periodicTaskService.lambdaUpdate()
                .eq(PeriodicTask::getPeriodicTaskId, id)
                .set(PeriodicTask::getEnableStatus, enable == 1 ? 1 : 0)
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();
        if (!ok) {
            throw new IllegalStateException("修改周期任务规则启停状态失败：规则可能已被并发修改，请刷新后重试");
        }
        if (enable == 1) {
            // 仅补齐本规则停用期间错过的期数，不扫描其它规则
            periodicTaskService.generatePending(id);
        }
        return true;
    }

    /**
     * 重试生成当期任务
     */
    @PostMapping("/{id}/retry")
    public boolean retry(@PathVariable("id") String id) {
        PeriodicTask existing = periodicTaskService.getById(id);
        if (existing == null || existing.getDeleteStatus() == null || existing.getDeleteStatus() != 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "周期任务规则不存在或已被删除");
        }
        if (!periodicTaskService.retry(id)) {
            throw new IllegalStateException("重试失败：规则可能已停用，或本期任务仍未生成成功，请查看后端日志后再次重试");
        }
        return true;
    }

    /**
     * 检查并生成当天到期的周期任务，返回生成数量
     */
    @PostMapping("/generate")
    public int generate() {
        return periodicTaskService.generateDueTasks();
    }

    /**
     * 立即补生成指定规则的待生成任务，返回生成数量
     */
    @PostMapping("/{id}/generate")
    public int generateForRule(@PathVariable("id") String id) {
        return periodicTaskService.generatePending(id);
    }

    /**
     * 历史缺口追溯：返回该规则应生成但台账无成功记录的到期日期（yyyy-MM-dd 列表）。
     * startDate / endDate 可空：默认从台账首条记录到今天；endDate 超过今天按今天。
     */
    @GetMapping("/{id}/gaps")
    public List<LocalDate> gaps(@PathVariable("id") String id,
                                @RequestParam(value = "startDate", required = false)
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                @RequestParam(value = "endDate", required = false)
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return periodicTaskService.findMissingPlanDates(id, startDate, endDate);
    }

    /**
     * 清理空值并裁剪首尾空格；不使用的周期条件字段置空
     */
    private void normalize(PeriodicTask rule) {
        if (rule.getTitle() != null) {
            rule.setTitle(rule.getTitle().trim());
        }
        rule.setContent(rule.getContent() == null ? "" : rule.getContent().trim());
        if (rule.getCronExpression() != null) {
            rule.setCronExpression(rule.getCronExpression().trim());
        }
        if (!CYCLE_WEEKLY.equals(rule.getCycleType())) {
            rule.setWeeklyDay(null);
        }
        if (!CYCLE_MONTHLY.equals(rule.getCycleType())) {
            rule.setMonthlyDay(null);
        }
        if (!CYCLE_CRON.equals(rule.getCycleType())) {
            rule.setCronExpression(null);
        }
    }

    /**
     * 逐项校验并抛出带具体原因的异常（统一错误协议：成功返回 true，失败抛 4xx）
     */
    private void validateOrThrow(PeriodicTask rule) {
        if (rule.getTitle() == null || rule.getTitle().isEmpty()) {
            throw new IllegalArgumentException("周期任务标题不能为空");
        }
        if (rule.getStartDate() == null) {
            throw new IllegalArgumentException("周期任务起始日期不能为空");
        }
        if (rule.getCycleType() == null || !CYCLE_TYPES.contains(rule.getCycleType())) {
            throw new IllegalArgumentException("周期类型不合法，仅支持 DAILY / WEEKLY / MONTHLY / CRON");
        }
        if (CYCLE_WEEKLY.equals(rule.getCycleType())
                && (rule.getWeeklyDay() == null || rule.getWeeklyDay() < 1 || rule.getWeeklyDay() > 7)) {
            throw new IllegalArgumentException("每周执行日必须在 1-7 之间");
        }
        if (CYCLE_MONTHLY.equals(rule.getCycleType())
                && (rule.getMonthlyDay() == null || rule.getMonthlyDay() < 1 || rule.getMonthlyDay() > 31)) {
            throw new IllegalArgumentException("每月执行日必须在 1-31 之间");
        }
        if (CYCLE_CRON.equals(rule.getCycleType())
                && CronExpressionUtils.parse(rule.getCronExpression()) == null) {
            throw new IllegalArgumentException("cron 表达式无效");
        }
    }
}
