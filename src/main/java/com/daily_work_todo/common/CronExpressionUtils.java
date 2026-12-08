package com.daily_work_todo.common;

import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * cron 表达式工具。
 *
 * 周期任务按「日期」粒度生成，每天最多一条，因此这里只关心 cron 命中的日期，
 * 时间部分（分、时、秒）仅用于在当天定位触发时刻。
 * 支持 5 位（分 时 日 月 周）与 6 位（秒 分 时 日 月 周）两种写法。
 */
public final class CronExpressionUtils {

    private CronExpressionUtils() {
    }

    /**
     * 解析 cron 表达式；格式非法时返回 null
     */
    public static CronExpression parse(String expression) {
        if (expression == null) {
            return null;
        }
        String value = expression.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            return null;
        }
        int fields = value.split(" ").length;
        if (fields == 5) {
            // 5 位表达式补上秒位，交给 Spring 的 6 位解析器
            value = "0 " + value;
        } else if (fields != 6) {
            return null;
        }
        try {
            return CronExpression.parse(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 找出不早于 from 的第一个命中日期；没有后续命中日期时返回 null
     */
    public static LocalDate nextFireDate(CronExpression cron, LocalDate from) {
        if (cron == null || from == null) {
            return null;
        }
        try {
            LocalDateTime next = cron.next(from.atStartOfDay().minusSeconds(1));
            return next == null ? null : next.toLocalDate();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
