package com.daily_work_todo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daily_work_todo.dto.PeriodicTaskQuery;
import com.daily_work_todo.entity.PeriodicTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 周期任务规则表(PeriodicTask)表数据库访问层
 */
@Mapper
public interface PeriodicTaskMapper extends BaseMapper<PeriodicTask> {

    /**
     * 统计未删除的周期规则：支持关键字与启用状态筛选
     */
    long countRules(@Param("q") PeriodicTaskQuery query);

    /**
     * 分页查询未删除的周期规则：按创建时间降序
     */
    List<PeriodicTask> selectRules(@Param("q") PeriodicTaskQuery query,
                                   @Param("offset") long offset,
                                   @Param("limit") long limit);
}
