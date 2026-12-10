package com.bharatair.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI/Swagger metadata matching the BharatAir Index API specification.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI bharatairOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("BharatAir Index API")
                        .description("Spring Boot REST API for BharatAir Index airfare analytics, recommendations, price alerts, and travel advisor (SIH26056)")
                        .version("2.0.0"));
    }
}
