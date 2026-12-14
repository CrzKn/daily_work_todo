package com.daily_work_todo.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 为所有 {@link RestController} 统一追加 "/api" 前缀。
 *
 * <p>前后端合体后，前端通过同源访问后端：
 *   <ul>
 *     <li>静态资源（原 Vite dist）由 Spring Boot 从 classpath:/static/ 直接提供，路径 /</li>
 *     <li>REST 接口由本配置统一追加 /api 前缀，路径 /api/xxx</li>
 *   </ul>
 *
 * <p>这样前端的 BASE_URL = '/api' 保持不变，既适配本地 Vite dev（代理到 :38080），
 * 也适配生产态同源访问（jar 内嵌静态资源）。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix("/api",
                HandlerTypePredicate.forAnnotation(RestController.class));
    }
}
