package com.portfolio.agencybanking.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH = "Bearer Authentication";

    @Bean
    public OpenAPI agencyBankingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Agency Banking & Payment Core API")
                        .description("""
                                Portfolio fintech backend demonstrating agency banking, POS transaction processing,
                                double-entry ledger accounting, ISO 8583 concepts, reversals, reconciliation,
                                payments, settlement, and Apache Fineract integration.
                                """)
                        .version("1.0.0"))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .name(BEARER_AUTH)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
