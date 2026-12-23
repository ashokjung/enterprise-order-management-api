package com.ashokjung.oms.platform.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The empty annotation matters: without it springdoc searches every class file for one when the docs are first opened. */
@Configuration
@OpenAPIDefinition
public class OpenApiConfiguration {

    @Bean
    OpenAPI omsApi(OmsProperties properties) {
        OpenAPI api = new OpenAPI()
                .info(new Info().title("Enterprise Order Management API").version("v1")
                        .description("Errors use application/problem+json with a stable `code`. "
                                + "Send X-Correlation-Id to trace a request through every message it causes."));
        if (properties.authEnabled()) {
            api.components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                    .addSecurityItem(new SecurityRequirement().addList("bearer"));
        }
        return api;
    }
}
