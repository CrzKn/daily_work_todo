package com.daily_work_todo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daily_work_todo.entity.PeriodicTaskGeneration;
import org.apache.ibatis.annotations.Mapper;

/**
 * 周期任务生成台账数据库访问层
 */
@Mapper
public interface PeriodicTaskGenerationMapper extends BaseMapper<PeriodicTaskGeneration> {
}
