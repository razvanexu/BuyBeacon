package com.buybeacon.backend.client;

import org.junit.jupiter.api.Test;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NominatimClientTest {

    private MockRestServiceServer server;
    private final NominatimClient client = new NominatimClient(
            new RestTemplateBuilder(restTemplate -> server = MockRestServiceServer.bindTo(restTemplate).build()),
            "https://map.example");

    @Test
    void sendsTheAddressEncodedAndAtMostOnceASecond() {
        server.expect(requestTo("https://map.example/search?format=jsonv2&addressdetails=1"
                        + "&q=Str.%20A%26B%20%2B%204%2C%20Ia%C8%99i&limit=40&countrycodes=ro"))
                .andExpect(header("User-Agent", "BuyBeacon/1.0"))
                .andRespond(withSuccess("[{\"lat\":\"47.1\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://map.example/reverse?format=jsonv2&addressdetails=1"
                        + "&lat=47.1&lon=27.5&layer=address"))
                .andRespond(withSuccess("{\"lat\":\"47.2\"}", MediaType.APPLICATION_JSON));
        long start = System.nanoTime();

        assertThat(client.findAddress("Str. A&B + 4, Iași").get(0).path("lat").asString()).isEqualTo("47.1");
        assertThat(client.addressAt(47.1, 27.5).path("lat").asString()).isEqualTo("47.2");

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofSeconds(1));
        server.verify();
    }

    @Test
    void theSameAddressIsReadOnce() {
        server.expect(requestTo(containsString("&q=Arad&"))).andRespond(withServerError());
        server.expect(requestTo(containsString("&q=Arad&")))
                .andRespond(withSuccess("[{\"lat\":\"46.1\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("&postalcode=310012&limit=40&countrycodes=ro")))
                .andRespond(withSuccess("[{\"lat\":\"46.2\"}]", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.findAddress("Arad")).isInstanceOf(RestClientException.class);
        assertThat(client.findAddress("Arad")).isEqualTo(client.findAddress("Arad"));
        assertThat(client.findPostalCode("310012")).isEqualTo(client.findPostalCode("310012"));
        server.verify();
    }
}
