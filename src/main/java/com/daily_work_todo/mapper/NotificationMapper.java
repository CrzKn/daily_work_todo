package com.daily_work_todo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daily_work_todo.entity.Notification;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站内通知表(Notification)表数据库访问层
 */
@Mapper
public interface NotificationMapper extends BaseMapper<Notification> {
}
