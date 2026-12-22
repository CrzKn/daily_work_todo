package com.daily_work_todo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daily_work_todo.dto.PersonalTaskQuery;
import com.daily_work_todo.entity.PersonalTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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
}
