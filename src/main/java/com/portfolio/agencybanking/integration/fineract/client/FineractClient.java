package com.portfolio.agencybanking.integration.fineract.client;

import com.portfolio.agencybanking.integration.fineract.config.FineractConfig.FineractProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Component
public class FineractClient {

    private static final String TENANT_HEADER = "Fineract-Platform-TenantId";

    private final RestClient restClient;
    private final FineractProperties properties;

    public FineractClient(RestClient.Builder restClientBuilder, FineractProperties properties) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .baseUrl(properties.baseUrl())
                .defaultHeader(TENANT_HEADER, properties.tenant())
                .defaultHeader("Authorization", basicAuthHeader(properties.username(), properties.password()))
                .build();
    }

    public <T> T post(String path, Object request, Class<T> responseType) {
        try {
            T response = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (httpRequest, httpResponse) -> {
                        throw new FineractIntegrationException("Fineract rejected the request");
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (httpRequest, httpResponse) -> {
                        throw new FineractIntegrationException("Fineract service is unavailable");
                    })
                    .body(responseType);
            return requireResponse(response);
        } catch (ResourceAccessException exception) {
            throw new FineractIntegrationException("Fineract request timed out or could not connect", exception);
        } catch (RestClientResponseException exception) {
            throw new FineractIntegrationException("Fineract returned an invalid response", exception);
        }
    }

    public <T> T get(String path, Class<T> responseType) {
        try {
            T response = restClient.get()
                    .uri(path)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (httpRequest, httpResponse) -> {
                        throw new FineractIntegrationException("Fineract rejected the request");
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (httpRequest, httpResponse) -> {
                        throw new FineractIntegrationException("Fineract service is unavailable");
                    })
                    .body(responseType);
            return requireResponse(response);
        } catch (ResourceAccessException exception) {
            throw new FineractIntegrationException("Fineract request timed out or could not connect", exception);
        } catch (RestClientResponseException exception) {
            throw new FineractIntegrationException("Fineract returned an invalid response", exception);
        }
    }

    public FineractProperties properties() {
        return properties;
    }

    private <T> T requireResponse(T response) {
        if (response == null) {
            throw new FineractIntegrationException("Fineract returned an empty response");
        }

        return response;
    }

    private String basicAuthHeader(String username, String password) {
        String credentials = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }
}
