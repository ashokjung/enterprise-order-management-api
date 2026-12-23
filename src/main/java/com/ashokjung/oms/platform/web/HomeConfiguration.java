package com.ashokjung.oms.platform.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Leads people who open the bare address in a browser to the API documentation. */
@Configuration
public class HomeConfiguration implements WebMvcConfigurer {

    static final String[] PATHS = {"/", "/swagger", "/swagger-ui", "/swagger-ui/"};

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String path : PATHS) {
            registry.addRedirectViewController(path, "/swagger-ui.html");
        }
    }
}
