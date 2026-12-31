package com.daily_work_todo.dto;

import lombok.Data;

import java.util.List;

/**
 * 统计与仪表盘总览数据
 */
@Data
public class StatsOverview {

    /** 时间范围内新建任务总数 */
    private long total;

    /** 时间范围内完成（归档）任务数 */
    private long completed;

    /** 完成率百分比，保留 1 位小数；任务总数为 0 时为 null */
    private Double completionRate;

    /** 逾期任务数：截止时间早于当前时间且未进入历史状态 */
    private long overdue;

    /** 各状态任务数，按状态排序值升序，末尾追加「未分类」 */
    private List<StatsNameCount> statusDistribution;

    /** 每日新增/完成趋势，按日期升序且已补齐缺失日期 */
    private List<DailyTrend> dailyTrend;

    /** 标签分布，按任务数降序取前 10，末尾追加「未分类」 */
    private List<StatsNameCount> tagDistribution;

    /** 周期规则生成成功率 */
    private PeriodicStat periodic;

    @Data
    public static class DailyTrend {

        /** 日期，格式 yyyy-MM-dd */
        private String date;

        /** 当日新增任务数 */
        private long created;

        /** 当日完成任务数（创建时间 + 归档时间均在区间内） */
        private long completed;

        /** 当日完成任务数（仅按归档时间，不受创建时间限制，包含老任务在区间内归档） */
        private long completedByArchive;

        public DailyTrend(String date, long created, long completed, long completedByArchive) {
            this.date = date;
            this.created = created;
            this.completed = completed;
            this.completedByArchive = completedByArchive;
        }
    }

    @Data
    public static class PeriodicStat {

        /** 参与统计的启用规则数（至少有一次生成记录） */
        private long total;

        /** 最近一次生成成功的规则数 */
        private long success;

        /** 成功率百分比，保留 1 位小数；参与统计规则数为 0 时为 null */
        private Double successRate;

        /** 启用但尚无生成记录（新建或未到生成时点）的规则数，不参与成功率计算 */
        private long pending;
    }
}
