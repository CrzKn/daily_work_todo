package com.daily_work_todo.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * 全局业务时间口径：全项目统一使用东八区（Asia/Shanghai）作为唯一业务时区。
 * <p>
 * 调度 cron、自动归档边界、周期生成「今天」、统计区间、导出时间与 SQL 时间参数必须全部经由本类取时间。
 * 禁止直接使用 {@code LocalDate.now()}、{@code LocalDateTime.now()}、{@code ZoneId.systemDefault()}，
 * 否则桌面版分发到非东八区机器后，「今天」判定、归档次日边界、逾期与趋势口径会出现 ±1 天偏差。
 */
public final class AppTime {

    /** 业务时区，与各 @Scheduled 的 zone 配置保持一致 */
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private AppTime() {
    }

    /** 业务时区的今天 */
    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    /** 业务时区的当前本地时间 */
    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }

    /** 业务时区某天的 00:00:00 本地时间 */
    public static LocalDateTime startOfDay(LocalDate date) {
        return date.atStartOfDay();
    }

    /** 业务时区今天 00:00:00 本地时间 */
    public static LocalDateTime todayStart() {
        return startOfDay(today());
    }

    /** 时间戳按业务时区转成本地日期 */
    public static LocalDate toLocalDate(Date date) {
        return date.toInstant().atZone(ZONE).toLocalDate();
    }

    /** 业务时区本地时间转时间戳 */
    public static Date toDate(LocalDateTime dateTime) {
        return Date.from(dateTime.atZone(ZONE).toInstant());
    }
}
