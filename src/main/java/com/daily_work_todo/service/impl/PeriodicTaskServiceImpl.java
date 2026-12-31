package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.common.CronExpressionUtils;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PeriodicTaskQuery;
import com.daily_work_todo.entity.PeriodicTask;
import com.daily_work_todo.entity.PeriodicTaskGeneration;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.mapper.PeriodicTaskGenerationMapper;
import com.daily_work_todo.mapper.PeriodicTaskMapper;
import com.daily_work_todo.service.NotificationService;
import com.daily_work_todo.service.PeriodicTaskService;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 周期任务规则表(PeriodicTask)表服务实现类
 */
@Slf4j
@Service
public class PeriodicTaskServiceImpl extends ServiceImpl<PeriodicTaskMapper, PeriodicTask> implements PeriodicTaskService {

    private static final String CYCLE_DAILY = "DAILY";
    private static final String CYCLE_WEEKLY = "WEEKLY";
    private static final String CYCLE_MONTHLY = "MONTHLY";
    private static final String CYCLE_CRON = "CRON";
    // 周期任务生成的实例默认落到"待办"状态
    private static final String DEFAULT_STATUS_ID = "status_todo";
    // 单条规则单次补生成的上限，避免异常数据导致长时间循环
    private static final int MAX_PENDING_PER_RULE = 1000;
    // 生成台账状态：成功 / 失败 / 处理中
    private static final String GEN_SUCCESS = "SUCCESS";
    private static final String GEN_FAIL = "FAIL";
    private static final String GEN_GENERATING = "GENERATING";
    // 台账失败原因最大长度（与列定义一致）
    private static final int GEN_FAIL_REASON_MAX = 255;

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private PeriodicTaskGenerationMapper generationMapper;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Override
    public PageResult<PeriodicTask> pageRules(PeriodicTaskQuery query) {
        query.normalize();
        long total = baseMapper.countRules(query);
        long page = query.normalizedPage();
        long size = query.normalizedSize();
        List<PeriodicTask> records = total == 0
                ? List.of()
                : baseMapper.selectRules(query, query.offset(), size);
        records.forEach(this::fillPlanInfo);
        return PageResult.of(total, records, page, size);
    }

    /**
     * 补生成所有启用规则从「上次生成日期+1期」到今天的到期任务。
     * 定时任务与页面访问共用该入口。
     */
    @Override
    public int generateDueTasks() {
        LocalDate today = LocalDate.now();
        List<PeriodicTask> rules = lambdaQuery()
                .eq(PeriodicTask::getDeleteStatus, 0)
                .eq(PeriodicTask::getEnableStatus, 1)
                .list();
        int generated = 0;
        for (PeriodicTask rule : rules) {
            generated += generatePending(rule, today);
        }
        if (generated > 0) {
            log.info("周期任务补生成完成，共生成 {} 条任务", generated);
        }
        return generated;
    }

    /**
     * 立即补生成指定规则的待生成任务
     */
    @Override
    public int generatePending(String id) {
        PeriodicTask rule = getById(id);
        if (!isEnabled(rule)) {
            return 0;
        }
        return generatePending(rule, LocalDate.now());
    }

    /**
     * 重试：优先重试失败的那一期；没有失败记录时按待生成日期补齐
     */
    @Override
    public boolean retry(String id) {
        PeriodicTask rule = getById(id);
        if (!isEnabled(rule)) {
            return false;
        }
        LocalDate failedDate = rule.getLastFailDate();
        if (failedDate == null) {
            return generatePending(rule, LocalDate.now()) > 0;
        }
        // 复用抢占 + 事务逻辑：并发/双击重试同一失败期时只生成一次
        TransactionTemplate tx = transactionTemplate();
        try {
            Boolean done = generateOnce(tx, rule, failedDate);
            if (!Boolean.TRUE.equals(done)) {
                return false;
            }
            notifySuccess(rule, failedDate);
            return true;
        } catch (Exception e) {
            log.error("周期任务重试生成失败，规则ID：{}，计划日期：{}", rule.getPeriodicTaskId(), failedDate, e);
            markFail(rule, failedDate, e.getMessage());
            notifyFail(rule, failedDate);
            return false;
        }
    }

    @Override
    public void fillPlanInfo(PeriodicTask rule) {
        rule.setNextPlanDate(calcNextPlanDate(rule));
        rule.setPendingCount(countPending(rule));
    }

    /**
     * 日期是否落在该规则的到期日上：不早于开始日期，且从该日期起第一个到期日就是它本身
     */
    @Override
    public boolean isDueDate(PeriodicTask rule, LocalDate date) {
        if (rule == null || date == null || rule.getCycleType() == null) {
            return false;
        }
        if (rule.getStartDate() != null && date.isBefore(rule.getStartDate())) {
            return false;
        }
        return date.equals(nextOnOrAfter(rule, date));
    }

    /**
     * 生成规则在 [起点, 今天] 区间内的所有待生成日期
     */
    private int generatePending(PeriodicTask rule, LocalDate today) {
        int generated = 0;
        TransactionTemplate tx = transactionTemplate();
        for (LocalDate planDate : pendingPlanDates(rule, today)) {
            try {
                // 事务内完成「抢占 → 保存任务 → 回写规则」：任一环节异常整体回滚，
                // 失败期不会留下孤儿任务，下一次补生成或重试可安全重来
                Boolean done = generateOnce(tx, rule, planDate);
                if (!Boolean.TRUE.equals(done)) {
                    // 未抢到（并发/多实例已推进），跳过该期继续
                    continue;
                }
                generated++;
                notifySuccess(rule, planDate);
            } catch (Exception e) {
                log.error("周期任务生成失败，规则ID：{}，计划日期：{}", rule.getPeriodicTaskId(), planDate, e);
                // 事务已回滚，任务与抢占均已撤销，仅落失败标记供提示与重试；
                // 失败即停止本轮后续期，避免后续成功期推进游标把失败期吞掉
                markFail(rule, planDate, e.getMessage());
                notifyFail(rule, planDate);
                break;
            }
        }
        return generated;
    }

    /**
     * 待生成日期 = 从 max(开始日期, 规则创建日期, 上次生成日期+1期) 起，到今天为止所有符合周期的日期
     */
    private List<LocalDate> pendingPlanDates(PeriodicTask rule, LocalDate today) {
        List<LocalDate> dates = new ArrayList<>();
        if (!isEnabled(rule) || rule.getStartDate() == null || today.isBefore(rule.getStartDate())) {
            return dates;
        }
        LocalDate from = rule.getStartDate();
        // 不回补规则创建之前的日期
        if (rule.getCreatedTime() != null) {
            LocalDate createdDate = rule.getCreatedTime().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            if (createdDate.isAfter(from)) {
                from = createdDate;
            }
        }
        // 上一轮存在未成功的失败期时，从该失败期重新补，避免被游标跳过
        LocalDate lastGenerated = rule.getLastGenerateDate();
        LocalDate lastFail = rule.getLastFailDate();
        if (lastFail != null && lastGenerated != null && !lastFail.isAfter(lastGenerated)) {
            if (lastFail.isAfter(from)) {
                from = lastFail;
            }
        } else if (lastGenerated != null) {
            // 已生成过的期数不再重复生成；按当前周期定义找「游标之后的下一个到期日」，
            // 而非游标 + 1 个周期——修改周期类型后游标仍是旧周期的日期，直接加周期会漏掉一期
            LocalDate afterLast = nextOnOrAfter(rule, lastGenerated.plusDays(1));
            if (afterLast != null && afterLast.isAfter(from)) {
                from = afterLast;
            }
        }
        LocalDate cursor = nextOnOrAfter(rule, from);
        while (cursor != null && !cursor.isAfter(today) && dates.size() < MAX_PENDING_PER_RULE) {
            dates.add(cursor);
            cursor = nextAfter(rule, cursor);
        }
        return dates;
    }

    /**
     * 抢占计划日期：仅当规则仍启用且未生成到该日期时更新成功，更新成功者负责生成任务
     */
    private boolean claimPlanDate(PeriodicTask rule, LocalDate planDate) {
        boolean claimed = lambdaUpdate()
                .eq(PeriodicTask::getPeriodicTaskId, rule.getPeriodicTaskId())
                .eq(PeriodicTask::getDeleteStatus, 0)
                .eq(PeriodicTask::getEnableStatus, 1)
                // 未生成到该期，或该期恰好是上一轮失败的期时允许抢占；
                // 抢占同时消费失败标记，保证并发/双击对同一失败期只生成一次
                .apply("(last_generate_date IS NULL OR last_generate_date < {0}"
                        + " OR (last_generate_date = {0} AND last_fail_date = {0}))", planDate)
                .set(PeriodicTask::getLastGenerateDate, planDate)
                .set(PeriodicTask::getLastFailDate, null)
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();
        if (claimed) {
            rule.setLastGenerateDate(planDate);
            rule.setLastFailDate(null);
        }
        return claimed;
    }

    /**
     * 在事务内执行「抢占计划日期 → 台账登记 → 保存任务 → 回写规则」。
     * 返回 TRUE 表示成功生成；返回 null 表示未抢占到或台账已成功（并发/多实例/已生成过）；
     * 抛异常表示生成失败，事务已整体回滚（抢占、台账与任务一并撤销）。
     */
    private Boolean generateOnce(TransactionTemplate tx, PeriodicTask rule, LocalDate planDate) {
        return tx.execute(status -> {
            if (!claimPlanDate(rule, planDate)) {
                return null;
            }
            // 台账兜底：同一「规则 + 计划日期」已成功过则跳过，避免任何路径下的重复生成
            if (!claimGeneration(rule, planDate)) {
                return null;
            }
            saveGeneratedTask(rule, planDate);
            return Boolean.TRUE;
        });
    }

    /**
     * 台账登记（须在事务内调用）：
     * 已存在成功记录返回 false；已存在失败记录则转为处理中允许重试；否则新建处理中记录。
     * (periodic_task_id, plan_date) 唯一键提供数据库级幂等兜底。
     */
    private boolean claimGeneration(PeriodicTask rule, LocalDate planDate) {
        String ruleId = rule.getPeriodicTaskId();
        Long succeeded = generationMapper.selectCount(Wrappers.<PeriodicTaskGeneration>lambdaQuery()
                .eq(PeriodicTaskGeneration::getPeriodicTaskId, ruleId)
                .eq(PeriodicTaskGeneration::getPlanDate, planDate)
                .eq(PeriodicTaskGeneration::getStatus, GEN_SUCCESS));
        if (succeeded != null && succeeded > 0) {
            return false;
        }
        int moved = generationMapper.update(null, Wrappers.<PeriodicTaskGeneration>lambdaUpdate()
                .eq(PeriodicTaskGeneration::getPeriodicTaskId, ruleId)
                .eq(PeriodicTaskGeneration::getPlanDate, planDate)
                .eq(PeriodicTaskGeneration::getStatus, GEN_FAIL)
                .set(PeriodicTaskGeneration::getStatus, GEN_GENERATING)
                .set(PeriodicTaskGeneration::getTaskId, null)
                .set(PeriodicTaskGeneration::getFailReason, null)
                .set(PeriodicTaskGeneration::getUpdatedTime, new Date()));
        if (moved > 0) {
            return true;
        }
        PeriodicTaskGeneration row = new PeriodicTaskGeneration();
        row.setPeriodicTaskId(ruleId);
        row.setPlanDate(planDate);
        row.setStatus(GEN_GENERATING);
        row.setCreatedTime(new Date());
        row.setUpdatedTime(new Date());
        generationMapper.insert(row);
        return true;
    }

    /**
     * 保存生成的周期任务、回写规则的最近生成任务 ID，并把台账置为成功（须在事务内调用）
     */
    private void saveGeneratedTask(PeriodicTask rule, LocalDate planDate) {
        PersonalTask task = new PersonalTask();
        task.setPtId(UUID.randomUUID().toString().replace("-", ""));
        task.setTitle(rule.getTitle());
        task.setContent(rule.getContent());
        task.setTagId(rule.getTagId());
        task.setPriorityId(rule.getPriorityId());
        Date now = new Date();
        task.setCreatedTme(now);
        task.setUpdatedTime(now);
        // 周期任务生成的实例默认落到"待办"状态；找不到时回退到排序最前的未删除状态
        PtStatus defaultStatus = ptStatusService.getById(DEFAULT_STATUS_ID);
        if (defaultStatus == null) {
            defaultStatus = ptStatusService.lambdaQuery()
                    .eq(PtStatus::getDeleteStatus, 0)
                    .orderByAsc(PtStatus::getPtStatusOrder)
                    .last("LIMIT 1")
                    .one();
        }
        if (defaultStatus != null) {
            task.setPtStatusId(defaultStatus.getPtStatusId());
        }
        personalTaskService.save(task);

        lambdaUpdate()
                .eq(PeriodicTask::getPeriodicTaskId, rule.getPeriodicTaskId())
                .set(PeriodicTask::getLastGenerateTaskId, task.getPtId())
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();

        generationMapper.update(null, Wrappers.<PeriodicTaskGeneration>lambdaUpdate()
                .eq(PeriodicTaskGeneration::getPeriodicTaskId, rule.getPeriodicTaskId())
                .eq(PeriodicTaskGeneration::getPlanDate, planDate)
                .set(PeriodicTaskGeneration::getStatus, GEN_SUCCESS)
                .set(PeriodicTaskGeneration::getTaskId, task.getPtId())
                .set(PeriodicTaskGeneration::getFailReason, null)
                .set(PeriodicTaskGeneration::getUpdatedTime, new Date()));

        rule.setLastGenerateTaskId(task.getPtId());
    }

    /**
     * 记录失败计划日期（在事务回滚之后调用，独立提交，供列表提示与重试）
     */
    private void markFail(PeriodicTask rule, LocalDate planDate, String reason) {
        lambdaUpdate()
                .eq(PeriodicTask::getPeriodicTaskId, rule.getPeriodicTaskId())
                .set(PeriodicTask::getLastFailDate, planDate)
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();
        rule.setLastFailDate(planDate);
        saveFailGeneration(rule, planDate, reason);
    }

    /**
     * 写入台账失败记录（事务回滚已撤销处理中记录，这里补写失败态供追溯）。
     * 台账写入失败只记录警告，不影响生成主流程。
     */
    private void saveFailGeneration(PeriodicTask rule, LocalDate planDate, String reason) {
        String failReason = truncate(reason, GEN_FAIL_REASON_MAX);
        try {
            int updated = generationMapper.update(null, Wrappers.<PeriodicTaskGeneration>lambdaUpdate()
                    .eq(PeriodicTaskGeneration::getPeriodicTaskId, rule.getPeriodicTaskId())
                    .eq(PeriodicTaskGeneration::getPlanDate, planDate)
                    .ne(PeriodicTaskGeneration::getStatus, GEN_SUCCESS)
                    .set(PeriodicTaskGeneration::getStatus, GEN_FAIL)
                    .set(PeriodicTaskGeneration::getTaskId, null)
                    .set(PeriodicTaskGeneration::getFailReason, failReason)
                    .set(PeriodicTaskGeneration::getUpdatedTime, new Date()));
            if (updated > 0) {
                return;
            }
            Long existed = generationMapper.selectCount(Wrappers.<PeriodicTaskGeneration>lambdaQuery()
                    .eq(PeriodicTaskGeneration::getPeriodicTaskId, rule.getPeriodicTaskId())
                    .eq(PeriodicTaskGeneration::getPlanDate, planDate));
            if (existed != null && existed > 0) {
                // 已存在成功记录，不覆盖
                return;
            }
            PeriodicTaskGeneration row = new PeriodicTaskGeneration();
            row.setPeriodicTaskId(rule.getPeriodicTaskId());
            row.setPlanDate(planDate);
            row.setStatus(GEN_FAIL);
            row.setFailReason(failReason);
            row.setCreatedTime(new Date());
            row.setUpdatedTime(new Date());
            generationMapper.insert(row);
        } catch (Exception e) {
            log.warn("写入周期生成台账失败，规则ID：{}，计划日期：{}", rule.getPeriodicTaskId(), planDate, e);
        }
    }

    private void notifySuccess(PeriodicTask rule, LocalDate planDate) {
        // 成功通知每规则只保留一条：固定业务键，命中后仅刷新正文为最近一次生成日期，避免每期一条无限膨胀
        upsertQuietly(NotificationService.TYPE_PERIODIC_SUCCESS, "周期任务已生成",
                "规则「" + taskTitle(rule) + "」已生成 " + planDate + " 的任务",
                NotificationService.TYPE_PERIODIC_SUCCESS + ":" + rule.getPeriodicTaskId());
    }

    private void notifyFail(PeriodicTask rule, LocalDate planDate) {
        notifyQuietly(NotificationService.TYPE_PERIODIC_FAIL, "周期任务生成失败",
                "规则「" + taskTitle(rule) + "」在 " + planDate + " 生成任务失败，请检查后重试",
                NotificationService.TYPE_PERIODIC_FAIL + ":" + rule.getPeriodicTaskId() + ":" + planDate);
    }

    private TransactionTemplate transactionTemplate() {
        return new TransactionTemplate(transactionManager);
    }

    /**
     * 发送站内通知；通知写入失败不影响任务生成结果
     */
    private void notifyQuietly(String type, String title, String content, String bizKey) {
        try {
            notificationService.createIfAbsent(type, title, content, bizKey);
        } catch (Exception e) {
            log.warn("写入站内通知失败，业务键：{}", bizKey, e);
        }
    }

    /**
     * 发送可覆盖的站内通知（同一业务键只保留一条）；通知写入失败不影响任务生成结果
     */
    private void upsertQuietly(String type, String title, String content, String bizKey) {
        try {
            notificationService.upsertByBizKey(type, title, content, bizKey);
        } catch (Exception e) {
            log.warn("写入站内通知失败，业务键：{}", bizKey, e);
        }
    }

    private String taskTitle(PeriodicTask rule) {
        return rule.getTitle() == null || rule.getTitle().isEmpty() ? "未命名规则" : rule.getTitle();
    }

    private boolean isEnabled(PeriodicTask rule) {
        return rule != null
                && Integer.valueOf(0).equals(rule.getDeleteStatus())
                && Integer.valueOf(1).equals(rule.getEnableStatus());
    }

    /**
     * 待补生成期数：启用规则中尚未生成的到期日期数量
     */
    private int countPending(PeriodicTask rule) {
        return pendingPlanDates(rule, LocalDate.now()).size();
    }

    /**
     * 历史缺口追溯：返回规则在 [from, to] 内应生成、但台账无成功记录的到期日期。
     * 为避免把台账启用前、无法追溯的历史期误判为缺口，扫描起点不早于该规则台账的首条计划日期。
     */
    @Override
    public List<LocalDate> findMissingPlanDates(String id, LocalDate from, LocalDate to) {
        PeriodicTask rule = getById(id);
        if (rule == null || rule.getStartDate() == null) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        LocalDate end = (to == null || to.isAfter(today)) ? today : to;
        LocalDate ledgerStart = earliestLedgerPlanDate(id);
        if (ledgerStart == null) {
            // 尚无台账记录，说明该规则还未在台账启用后生成过，无从追溯
            return List.of();
        }
        LocalDate start = from == null || from.isBefore(ledgerStart) ? ledgerStart : from;
        if (start.isAfter(end)) {
            return List.of();
        }
        List<LocalDate> expected;
        try {
            expected = dueDatesBetween(rule, start, end);
        } catch (Exception e) {
            log.warn("计算周期规则到期日期失败，规则ID：{}", id, e);
            return List.of();
        }
        if (expected.isEmpty()) {
            return List.of();
        }
        Set<LocalDate> succeeded = new HashSet<>();
        List<PeriodicTaskGeneration> rows = generationMapper.selectList(
                Wrappers.<PeriodicTaskGeneration>lambdaQuery()
                        .eq(PeriodicTaskGeneration::getPeriodicTaskId, id)
                        .eq(PeriodicTaskGeneration::getStatus, GEN_SUCCESS)
                        .between(PeriodicTaskGeneration::getPlanDate, start, end));
        for (PeriodicTaskGeneration row : rows) {
            succeeded.add(row.getPlanDate());
        }
        List<LocalDate> missing = new ArrayList<>();
        for (LocalDate date : expected) {
            if (!succeeded.contains(date)) {
                missing.add(date);
            }
        }
        return missing;
    }

    /**
     * 规则台账最早的计划日期，作为可追溯起点；无记录返回 null
     */
    private LocalDate earliestLedgerPlanDate(String id) {
        List<PeriodicTaskGeneration> rows = generationMapper.selectList(
                Wrappers.<PeriodicTaskGeneration>lambdaQuery()
                        .eq(PeriodicTaskGeneration::getPeriodicTaskId, id)
                        .orderByAsc(PeriodicTaskGeneration::getPlanDate)
                        .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0).getPlanDate();
    }

    /**
     * 规则在 [from, to] 内所有符合周期条件的日期，单次最多 MAX_PENDING_PER_RULE 条
     */
    private List<LocalDate> dueDatesBetween(PeriodicTask rule, LocalDate from, LocalDate to) {
        List<LocalDate> dates = new ArrayList<>();
        LocalDate cursor = nextOnOrAfter(rule, from);
        while (cursor != null && !cursor.isAfter(to) && dates.size() < MAX_PENDING_PER_RULE) {
            dates.add(cursor);
            cursor = nextAfter(rule, cursor);
        }
        return dates;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * 计算下次计划日期：不早于开始日期、不早于当天、符合周期条件、已生成过的期数之后
     */
    private LocalDate calcNextPlanDate(PeriodicTask rule) {
        if (!isEnabled(rule)) {
            return null;
        }
        LocalDate today = LocalDate.now();
        LocalDate base = rule.getStartDate() == null ? today : rule.getStartDate();
        if (base.isBefore(today)) {
            base = today;
        }
        LocalDate candidate = nextOnOrAfter(rule, base);
        if (candidate == null) {
            return null;
        }
        LocalDate lastGenerated = rule.getLastGenerateDate();
        if (lastGenerated != null && !candidate.isAfter(lastGenerated)) {
            candidate = nextOnOrAfter(rule, lastGenerated.plusDays(1));
        }
        return candidate;
    }

    /**
     * 从指定日期起，找第一个满足周期条件的日期
     */
    private LocalDate nextOnOrAfter(PeriodicTask rule, LocalDate base) {
        String cycleType = rule.getCycleType();
        if (CYCLE_DAILY.equals(cycleType)) {
            return base;
        }
        if (CYCLE_WEEKLY.equals(cycleType)) {
            if (rule.getWeeklyDay() == null) {
                return null;
            }
            int diff = (rule.getWeeklyDay() - base.getDayOfWeek().getValue() + 7) % 7;
            return base.plusDays(diff);
        }
        if (CYCLE_MONTHLY.equals(cycleType)) {
            if (rule.getMonthlyDay() == null) {
                return null;
            }
            return nextMonthly(base, rule.getMonthlyDay());
        }
        if (CYCLE_CRON.equals(cycleType)) {
            return CronExpressionUtils.nextFireDate(CronExpressionUtils.parse(rule.getCronExpression()), base);
        }
        return null;
    }

    /**
     * 从指定日期之后，找下一期日期
     */
    private LocalDate nextAfter(PeriodicTask rule, LocalDate current) {
        String cycleType = rule.getCycleType();
        if (CYCLE_DAILY.equals(cycleType)) {
            return current.plusDays(1);
        }
        if (CYCLE_WEEKLY.equals(cycleType)) {
            return current.plusWeeks(1);
        }
        if (CYCLE_MONTHLY.equals(cycleType)) {
            return nextMonthly(current.plusDays(1), rule.getMonthlyDay());
        }
        if (CYCLE_CRON.equals(cycleType)) {
            return CronExpressionUtils.nextFireDate(
                    CronExpressionUtils.parse(rule.getCronExpression()), current.plusDays(1));
        }
        return null;
    }

    /**
     * 按月查找日期；当月不存在该日（如 2 月 30 日）时跳过，不顺延到月末
     */
    private LocalDate nextMonthly(LocalDate base, Integer monthlyDay) {
        if (monthlyDay == null) {
            return null;
        }
        LocalDate cursor = base.withDayOfMonth(1);
        for (int i = 0; i < 24; i++) {
            if (monthlyDay <= cursor.lengthOfMonth()) {
                LocalDate date = cursor.withDayOfMonth(monthlyDay);
                if (!date.isBefore(base)) {
                    return date;
                }
            }
            cursor = cursor.plusMonths(1);
        }
        return null;
    }
}
