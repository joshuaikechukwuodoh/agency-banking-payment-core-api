package com.portfolio.agencybanking.integration.fineract.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(FineractConfig.FineractProperties.class)
public class FineractConfig {

    @Bean
    public RestClient.Builder fineractRestClientBuilder() {
        return RestClient.builder();
    }

    @ConfigurationProperties(prefix = "fineract")
    public record FineractProperties(
            String baseUrl,
            String username,
            String password,
            String tenant,
            Long officeId,
            Long savingsProductId
    ) {
        public String baseUrl() {
            return valueOrDefault(baseUrl, "http://localhost:8443/fineract-provider/api/v1");
        }

        public String username() {
            return valueOrDefault(username, "");
        }

        public String password() {
            return valueOrDefault(password, "");
        }

        public String tenant() {
            return valueOrDefault(tenant, "default");
        }

        public Long officeId() {
            return officeId == null ? 1L : officeId;
        }

        public Long savingsProductId() {
            return savingsProductId == null ? 1L : savingsProductId;
        }

        private String valueOrDefault(String value, String defaultValue) {
            return value == null || value.isBlank() ? defaultValue : value;
        }
    }
}
