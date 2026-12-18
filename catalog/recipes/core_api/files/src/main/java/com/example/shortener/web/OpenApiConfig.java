package com.example.shortener.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI contract metadata; marks exactly the operations ApiKeyFilter protects. */
@Configuration
public class OpenApiConfig {

    private static final String SCHEME = "apiKey";

    @Bean
    OpenAPI shortenerOpenApi(ObjectProvider<BuildProperties> build) {
        BuildProperties props = build.getIfAvailable();
        return new OpenAPI()
                .info(new Info().title("URL Shortener").version(props != null ? props.getVersion() : "dev"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .name(ApiKeyFilter.HEADER)));
    }

    @Bean
    OpenApiCustomizer apiKeyRequirements() {
        return api -> api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, op) -> {
            String concrete = path.replaceAll("\\{[^}]+}", "x");
            if (ApiKeyFilter.requiresKey(method.name(), concrete)) {
                op.addSecurityItem(new SecurityRequirement().addList(SCHEME));
            }
        }));
    }
}
