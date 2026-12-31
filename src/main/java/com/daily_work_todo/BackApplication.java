package com.daily_work_todo;

import com.daily_work_todo.common.AppTime;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@MapperScan("com.daily_work_todo.mapper")
@SpringBootApplication
@EnableScheduling
public class BackApplication {

    public static void main(String[] args) {
        // 进程级锚定业务时区：H2 的 CURRENT_TIMESTAMP、SimpleDateFormat、JDBC 时间戳转换都跟随 JVM 默认时区，
        // 不锚定会让「今天」的判定出现多个口径（详见 AppTime）
        TimeZone.setDefault(TimeZone.getTimeZone(AppTime.ZONE));
        SpringApplication.run(BackApplication.class, args);
    }

}
