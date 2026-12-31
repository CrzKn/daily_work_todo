package com.daily_work_todo.mapper;

import com.daily_work_todo.dto.StatsDailyCount;
import com.daily_work_todo.dto.StatsNameCount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统计与仪表盘数据访问层
 */
@Mapper
public interface StatsMapper {

    /**
     * 统计时间范围内新建的任务总数（含已归档任务）
     */
    long countCreatedTasks(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 统计时间范围内完成（写入归档时间）的任务数
     */
    long countCompletedTasks(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 统计逾期任务数：截止时间早于当前时间且所在状态不视为已完成
     *
     * @param now 业务时区的当前时间，禁止使用 SQL 的 CURRENT_TIMESTAMP，避免数据库会话时区与业务时区分叉
     */
    long countOverdueTasks(@Param("now") LocalDateTime now);

    /**
     * 统计时间范围内新建但未归类到有效状态的任务数
     */
    long countUncategorizedTasks(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 统计时间范围内新建但没有有效标签的任务数
     */
    long countUntaggedTasks(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 各状态任务数，按状态排序值升序，无数据的状态返回 0
     */
    List<StatsNameCount> selectStatusDistribution(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 每日新增任务数
     */
    List<StatsDailyCount> selectCreatedDaily(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 每日完成（归档）任务数
     */
    List<StatsDailyCount> selectCompletedDaily(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 每日完成任务数（仅按归档时间，不受创建时间限制，包含老任务在区间内归档）
     */
    List<StatsDailyCount> selectCompletedDailyByArchive(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);

    /**
     * 标签分布：按任务数降序取前 10，任务的多标签拆开分别计数
     */
    List<StatsNameCount> selectTagDistribution(@Param("start") LocalDate start, @Param("endExclusive") LocalDate endExclusive);
}
