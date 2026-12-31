package com.daily_work_todo.service.impl;

import com.daily_work_todo.common.AppTime;
import com.daily_work_todo.dto.StatsDailyCount;
import com.daily_work_todo.dto.StatsNameCount;
import com.daily_work_todo.dto.StatsOverview;
import com.daily_work_todo.entity.PeriodicTask;
import com.daily_work_todo.mapper.StatsMapper;
import com.daily_work_todo.service.PeriodicTaskService;
import com.daily_work_todo.service.StatsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计与仪表盘服务实现：聚合由 SQL 完成，这里只做区间补全与比率计算
 */
@Service
public class StatsServiceImpl implements StatsService {

    /** 默认统计区间天数（含今天） */
    private static final int DEFAULT_RANGE_DAYS = 7;

    /** 分布类图表最多展示的标签数，与 SQL 中 LIMIT 保持一致 */
    private static final int TAG_DISTRIBUTION_LIMIT = 10;

    @Autowired
    private StatsMapper statsMapper;

    @Autowired
    private PeriodicTaskService periodicTaskService;

    @Override
    public StatsOverview overview(LocalDate startDate, LocalDate endDate) {
        LocalDate end = endDate == null ? AppTime.today() : endDate;
        LocalDate start = startDate == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1) : startDate;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("开始日期不能晚于结束日期");
        }

        LocalDate endExclusive = end.plusDays(1);
        StatsOverview overview = new StatsOverview();
        long total = statsMapper.countCreatedTasks(start, endExclusive);
        long completed = statsMapper.countCompletedTasks(start, endExclusive);
        overview.setTotal(total);
        overview.setCompleted(completed);
        overview.setCompletionRate(percent(completed, total));
        overview.setOverdue(statsMapper.countOverdueTasks(AppTime.now()));
        overview.setStatusDistribution(buildStatusDistribution(start, endExclusive));
        overview.setDailyTrend(buildDailyTrend(start, endExclusive));
        overview.setTagDistribution(buildTagDistribution(start, endExclusive));
        overview.setPeriodic(buildPeriodicStat());
        return overview;
    }

    /**
     * 各状态分布：末尾追加「未归类到有效状态」的任务
     */
    private List<StatsNameCount> buildStatusDistribution(LocalDate start, LocalDate endExclusive) {
        List<StatsNameCount> result = new ArrayList<>(statsMapper.selectStatusDistribution(start, endExclusive));
        long uncategorized = statsMapper.countUncategorizedTasks(start, endExclusive);
        if (uncategorized > 0) {
            result.add(nameCount("未分类", uncategorized));
        }
        return result;
    }

    /**
     * 每日趋势：按日期升序补齐区间内无数据的日期，缺失值补 0
     */
    private List<StatsOverview.DailyTrend> buildDailyTrend(LocalDate start, LocalDate endExclusive) {
        Map<String, Long> createdMap = toDateMap(statsMapper.selectCreatedDaily(start, endExclusive));
        Map<String, Long> completedMap = toDateMap(statsMapper.selectCompletedDaily(start, endExclusive));
        Map<String, Long> completedByArchiveMap = toDateMap(statsMapper.selectCompletedDailyByArchive(start, endExclusive));
        List<StatsOverview.DailyTrend> trend = new ArrayList<>();
        for (LocalDate day = start; day.isBefore(endExclusive); day = day.plusDays(1)) {
            String key = day.toString();
            trend.add(new StatsOverview.DailyTrend(
                    key,
                    createdMap.getOrDefault(key, 0L),
                    completedMap.getOrDefault(key, 0L),
                    completedByArchiveMap.getOrDefault(key, 0L)));
        }
        return trend;
    }

    private Map<String, Long> toDateMap(List<StatsDailyCount> counts) {
        Map<String, Long> map = new HashMap<>();
        for (StatsDailyCount item : counts) {
            map.put(item.getDate().toString(), item.getValue());
        }
        return map;
    }

    /**
     * 标签分布：SQL 已按任务数降序取前 N，末尾追加「未分类」
     */
    private List<StatsNameCount> buildTagDistribution(LocalDate start, LocalDate endExclusive) {
        List<StatsNameCount> result = new ArrayList<>(statsMapper.selectTagDistribution(start, endExclusive));
        if (result.size() > TAG_DISTRIBUTION_LIMIT) {
            result = new ArrayList<>(result.subList(0, TAG_DISTRIBUTION_LIMIT));
        }
        long untagged = statsMapper.countUntaggedTasks(start, endExclusive);
        if (untagged > 0) {
            result.add(nameCount("未分类", untagged));
        }
        return result;
    }

    /**
     * 周期规则生成成功率：最近一次生成晚于（或等于）最近一次失败即视为成功
     */
    private StatsOverview.PeriodicStat buildPeriodicStat() {
        List<PeriodicTask> rules = periodicTaskService.lambdaQuery()
                .eq(PeriodicTask::getDeleteStatus, 0)
                .list();
        long success = rules.stream()
                .filter(rule -> rule.getLastGenerateDate() != null)
                .filter(rule -> rule.getLastFailDate() == null
                        || !rule.getLastFailDate().isAfter(rule.getLastGenerateDate()))
                .count();
        StatsOverview.PeriodicStat stat = new StatsOverview.PeriodicStat();
        stat.setTotal(rules.size());
        stat.setSuccess(success);
        stat.setSuccessRate(percent(success, rules.size()));
        return stat;
    }

    private StatsNameCount nameCount(String name, long value) {
        StatsNameCount item = new StatsNameCount();
        item.setName(name);
        item.setValue(value);
        return item;
    }

    /**
     * 计算百分比并保留 1 位小数，分母为 0 时返回 null
     */
    private Double percent(long part, long total) {
        if (total <= 0) {
            return null;
        }
        return Math.round(part * 1000.0 / total) / 10.0;
    }
}
