package com.portfolio.agencybanking.integration.fineract.client;

import com.portfolio.agencybanking.integration.fineract.config.FineractConfig.FineractProperties;
import com.portfolio.agencybanking.integration.fineract.dto.FineractCustomerRequest;
import com.portfolio.agencybanking.integration.fineract.dto.FineractCustomerResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FineractClientTest {

    @Test
    void successfulClientResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FineractClient client = new FineractClient(builder, properties());
        server.expect(once(), requestTo("http://localhost:8443/fineract-provider/api/v1/clients"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"resourceId\":42}", MediaType.APPLICATION_JSON));

        FineractCustomerResponse response = client.post("/clients", customerRequest(), FineractCustomerResponse.class);

        assertThat(response.externalId()).isEqualTo(42L);
        server.verify();
    }

    @Test
    void failed4xxResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FineractClient client = new FineractClient(builder, properties());
        server.expect(requestTo("http://localhost:8443/fineract-provider/api/v1/clients"))
                .andRespond(withBadRequest().body("{\"developerMessage\":\"bad credentials\"}"));

        assertThatThrownBy(() -> client.post("/clients", customerRequest(), FineractCustomerResponse.class))
                .isInstanceOf(FineractIntegrationException.class)
                .hasMessage("Fineract rejected the request");
    }

    @Test
    void failed5xxResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FineractClient client = new FineractClient(builder, properties());
        server.expect(requestTo("http://localhost:8443/fineract-provider/api/v1/clients"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.post("/clients", customerRequest(), FineractCustomerResponse.class))
                .isInstanceOf(FineractIntegrationException.class)
                .hasMessage("Fineract service is unavailable");
    }

    @Test
    void timeoutHandling() {
        RestClient.Builder builder = RestClient.builder()
                .requestFactory((uri, httpMethod) -> {
                    throw new SocketTimeoutException("timeout");
                });
        FineractClient client = new FineractClient(builder, properties());

        assertThatThrownBy(() -> client.get("/clients/1", FineractCustomerResponse.class))
                .isInstanceOf(FineractIntegrationException.class)
                .hasMessage("Fineract request timed out or could not connect");
    }

    @Test
    void tenantAndAuthHeadersAreSent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FineractClient client = new FineractClient(builder, properties());
        server.expect(requestTo("http://localhost:8443/fineract-provider/api/v1/clients"))
                .andExpect(header("Fineract-Platform-TenantId", "sandbox"))
                .andExpect(header("Authorization", "Basic c2FuZGJveFVzZXI6c2FuZGJveFBhc3M="))
                .andRespond(withSuccess("{\"resourceId\":42}", MediaType.APPLICATION_JSON));

        client.post("/clients", customerRequest(), FineractCustomerResponse.class);

        server.verify();
    }

    private FineractProperties properties() {
        return new FineractProperties(
                "http://localhost:8443/fineract-provider/api/v1",
                "sandboxUser",
                "sandboxPass",
                "sandbox",
                7L,
                9L
        );
    }

    private FineractCustomerRequest customerRequest() {
        return new FineractCustomerRequest(
                7L,
                "Ada",
                "Lovelace",
                "08012345678",
                "ada@example.com",
                "CUS-001",
                true,
                "29 September 2026",
                "dd MMMM yyyy",
                "en"
        );
    }
}
