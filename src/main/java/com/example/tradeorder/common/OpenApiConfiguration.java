package com.example.tradeorder.common;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenAPI tradeOrderOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Trade Order Management & Portfolio Service API")
                .version("v1")
                .description("REST API for accounts, cash deposits, limit orders, holdings, and trades."));
    }
}
