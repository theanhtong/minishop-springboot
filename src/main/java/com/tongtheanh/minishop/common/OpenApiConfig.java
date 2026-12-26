package com.tongtheanh.minishop.common;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Mini Shop API",
        version = "1.0",
        description = "A personal learning project, not a real shop."))
public class OpenApiConfig {
}
