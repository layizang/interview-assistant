package com.interview.config;

import com.interview.auth.JwtInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    /**
     * 给所有 @RestController 统一加 /api/v1 前缀。
     * Controller 里只写业务路径，例如 @RequestMapping("/auth")，实际访问 /api/v1/auth/register。
     */
    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix("/api/v1", c -> c.isAnnotationPresent(RestController.class));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/v1/auth/register",  // 注册、登录不需要 token
                        "/api/v1/auth/login",
                        "/error"
                );
    }

    /**
     * 联调期跨域配置。前端跑在 5173/5500 等端口，与后端 8080 不同源。
     * allowedOriginPatterns("*") 配合 allowCredentials(true) 是 Spring 5.3+ 的写法，
     * 老版本用 allowedOrigins("*") 会直接报错。
     * 上线前把 pattern 收窄到真实域名。
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
