package com.daily_work_todo.common;

import com.daily_work_todo.entity.PeriodicTask;

import java.util.Set;

/**
 * 周期任务规则定义校验。
 *
 * 新建/修改接口与数据导入共用同一套规则：导入若不校验周期类型与 cron 语法，
 * 非法规则会直接入库，随后 nextFireDate 恒为 null、永不生成任务且没有任何提示。
 */
public final class PeriodicRuleValidator {

    private static final String CYCLE_WEEKLY = "WEEKLY";
    private static final String CYCLE_MONTHLY = "MONTHLY";
    private static final String CYCLE_CRON = "CRON";
    private static final Set<String> CYCLE_TYPES =
            Set.of("DAILY", CYCLE_WEEKLY, CYCLE_MONTHLY, CYCLE_CRON);

    private PeriodicRuleValidator() {
    }

    /**
     * 校验规则定义，返回 null 表示通过，否则返回可直接展示给用户的中文原因
     */
    public static String check(PeriodicTask rule) {
        if (rule == null) {
            return "周期任务规则不能为空";
        }
        if (rule.getTitle() == null || rule.getTitle().isEmpty()) {
            return "周期任务标题不能为空";
        }
        if (rule.getStartDate() == null) {
            return "周期任务起始日期不能为空";
        }
        if (rule.getCycleType() == null || !CYCLE_TYPES.contains(rule.getCycleType())) {
            return "周期类型不合法，仅支持 DAILY / WEEKLY / MONTHLY / CRON";
        }
        if (CYCLE_WEEKLY.equals(rule.getCycleType())
                && (rule.getWeeklyDay() == null || rule.getWeeklyDay() < 1 || rule.getWeeklyDay() > 7)) {
            return "每周执行日必须在 1-7 之间";
        }
        if (CYCLE_MONTHLY.equals(rule.getCycleType())
                && (rule.getMonthlyDay() == null || rule.getMonthlyDay() < 1 || rule.getMonthlyDay() > 31)) {
            return "每月执行日必须在 1-31 之间";
        }
        if (CYCLE_CRON.equals(rule.getCycleType())
                && CronExpressionUtils.parse(rule.getCronExpression()) == null) {
            return "cron 表达式无效";
        }
        return null;
    }
}
