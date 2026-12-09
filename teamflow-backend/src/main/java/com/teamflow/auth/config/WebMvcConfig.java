package com.teamflow.auth.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration 
public class WebMvcConfig  implements WebMvcConfigurer{

    private final OriginCheckInterceptor originCheck;

    public WebMvcConfig(OriginCheckInterceptor originCheck) {
        this.originCheck = originCheck;
    }

    @Override 
    public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(originCheck)
            .addPathPatterns("/api/auth/refresh", "/api/auth/logout");
    }
}
