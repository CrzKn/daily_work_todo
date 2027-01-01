package com.daily_work_todo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 桌面版优雅停机入口：桌面壳（Electron）退出时关闭子进程 stdin，
 * 本组件读到 EOF 后关闭 Spring 上下文，触发 Tomcat 停止接收请求、
 * 在途请求处理完成、HikariCP 关闭与 H2 checkpoint 落盘。
 * <p>
 * 仅在传入 --dwt.shutdown.watch-stdin=true 时生效，开发态（mvnw spring-boot:run）
 * 与 Web 部署不受影响。
 */
@Component
@ConditionalOnProperty(name = "dwt.shutdown.watch-stdin", havingValue = "true")
public class StdinShutdownWatcher implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StdinShutdownWatcher.class);

    private final ConfigurableApplicationContext context;

    public StdinShutdownWatcher(ConfigurableApplicationContext context) {
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread watcher = new Thread(this::awaitStdinEof, "stdin-shutdown-watcher");
        // daemon 线程：正常 Ctrl+C 退出时不需要它来收尾
        watcher.setDaemon(true);
        watcher.start();
    }

    private void awaitStdinEof() {
        try {
            while (System.in.read() != -1) {
                // 桌面壳不写入 stdin，忽略任何输入
            }
        } catch (IOException e) {
            log.warn("stdin 读取异常，按 EOF 处理: {}", e.getMessage());
        }
        log.info("检测到 stdin EOF，开始优雅停机");
        System.exit(SpringApplication.exit(context, () -> 0));
    }
}
