package com.daily_work_todo.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.daily_work_todo.common.CronExpressionUtils;
import com.daily_work_todo.dto.PageResult;
import com.daily_work_todo.dto.PeriodicTaskQuery;
import com.daily_work_todo.entity.PeriodicTask;
import com.daily_work_todo.entity.PersonalTask;
import com.daily_work_todo.entity.PtStatus;
import com.daily_work_todo.mapper.PeriodicTaskMapper;
import com.daily_work_todo.service.NotificationService;
import com.daily_work_todo.service.PeriodicTaskService;
import com.daily_work_todo.service.PersonalTaskService;
import com.daily_work_todo.service.PtStatusService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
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

    @Autowired
    private PersonalTaskService personalTaskService;

    @Autowired
    private PtStatusService ptStatusService;

    @Autowired
    private NotificationService notificationService;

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
        return generateTask(rule, failedDate);
    }

    @Override
    public void fillPlanInfo(PeriodicTask rule) {
        rule.setNextPlanDate(calcNextPlanDate(rule));
        rule.setPendingCount(countPending(rule));
    }

    /**
     * 生成规则在 [起点, 今天] 区间内的所有待生成日期
     */
    private int generatePending(PeriodicTask rule, LocalDate today) {
        int generated = 0;
        for (LocalDate planDate : pendingPlanDates(rule, today)) {
            // 先以数据库条件更新抢占该计划日期，保证并发/多实例下同一期只生成一次
            if (!claimPlanDate(rule, planDate)) {
                continue;
            }
            if (generateTask(rule, planDate)) {
                generated++;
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
        // 已生成过的期数不再重复生成
        LocalDate lastGenerated = rule.getLastGenerateDate();
        if (lastGenerated != null) {
            LocalDate afterLast = nextAfter(rule, lastGenerated);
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
                .apply("(last_generate_date IS NULL OR last_generate_date < {0})", planDate)
                .set(PeriodicTask::getLastGenerateDate, planDate)
                .set(PeriodicTask::getUpdatedTime, new Date())
                .update();
        if (claimed) {
            rule.setLastGenerateDate(planDate);
        }
        return claimed;
    }

    /**
     * 生成一条任务实例，并记录生成结果
     */
    private boolean generateTask(PeriodicTask rule, LocalDate planDate) {
        try {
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
                    .set(PeriodicTask::getLastFailDate, null)
                    .set(PeriodicTask::getUpdatedTime, new Date())
                    .update();

            rule.setLastGenerateTaskId(task.getPtId());
            rule.setLastFailDate(null);
            notifyQuietly(NotificationService.TYPE_PERIODIC_SUCCESS, "周期任务已生成",
                    "规则「" + taskTitle(rule) + "」已生成 " + planDate + " 的任务",
                    NotificationService.TYPE_PERIODIC_SUCCESS + ":" + rule.getPeriodicTaskId() + ":" + planDate);
            return true;
        } catch (Exception e) {
            log.error("周期任务生成失败，规则ID：{}，计划日期：{}", rule.getPeriodicTaskId(), planDate, e);
            lambdaUpdate()
                    .eq(PeriodicTask::getPeriodicTaskId, rule.getPeriodicTaskId())
                    .set(PeriodicTask::getLastFailDate, planDate)
                    .set(PeriodicTask::getUpdatedTime, new Date())
                    .update();
            rule.setLastFailDate(planDate);
            notifyQuietly(NotificationService.TYPE_PERIODIC_FAIL, "周期任务生成失败",
                    "规则「" + taskTitle(rule) + "」在 " + planDate + " 生成任务失败，请检查后重试",
                    NotificationService.TYPE_PERIODIC_FAIL + ":" + rule.getPeriodicTaskId() + ":" + planDate);
            return false;
        }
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
            candidate = nextAfter(rule, lastGenerated);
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
