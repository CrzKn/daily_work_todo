package com.daily_work_todo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.entity.PersonalTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 个人任务表(PersonalTask)表数据库访问层
 *
 * @author makejava
 * @since 2026-11-07 20:33:13
 */
@Mapper
public interface PersonalTaskMapper extends BaseMapper<PersonalTask> {

    /**
     * 统计看板任务：排除已归档，支持关键字/优先级/标签/状态筛选
     */
    long countBoardTasks(@Param("q") PersonalTaskQuery query);

    /**
     * 分页查询看板任务：手动排序值优先 → 优先级排序值升序 → 创建时间降序 → 更新时间降序
     */
    List<PersonalTask> selectBoardTasks(@Param("q") PersonalTaskQuery query,
                                        @Param("offset") long offset,
                                        @Param("limit") long limit);

    /**
     * 统计已归档任务：支持关键字/优先级/标签/归档时间筛选
     */
    long countHistoryTasks(@Param("q") PersonalTaskQuery query);

    /**
     * 分页查询已归档任务：按归档时间降序 → 创建时间降序 → 更新时间降序
     */
    List<PersonalTask> selectHistoryTasks(@Param("q") PersonalTaskQuery query,
                                          @Param("offset") long offset,
                                          @Param("limit") long limit);

    /**
     * 截止提醒扫描候选：有截止时间、到期时间不晚于 soon、未归档、状态不属于 is_history=1，
     * 按主键 keyset 分批返回（只取 pt_id/title/deadline_time），避免历史积压导致全量加载
     *
     * @param soon     扫描上界（当前时间 + 24 小时）
     * @param lastPtId 上一批最后一条主键，首批传 null
     * @param limit    单批条数
     */
    List<PersonalTask> selectDeadlineScanBatch(@Param("soon") Date soon,
                                               @Param("lastPtId") String lastPtId,
                                               @Param("limit") int limit);
}
