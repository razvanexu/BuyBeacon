package com.buybeacon.backend.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver();

    @ParameterizedTest
    @CsvSource({"203.0.113.7,203.0.113.7",
            "2001:db8:1:2:aaaa:bbbb:cccc:dddd,2001:db8:1:2:0:0:0:0/64",
            "2001:DB8:1:2::1,2001:db8:1:2:0:0:0:0/64",
            "2001:db8:1:3::1,2001:db8:1:3:0:0:0:0/64",
            "::ffff:203.0.113.7,203.0.113.7",
            "not:an:address,not:an:address"})
    void addressesOfOneIpv6NetworkCountAsOneClient(String address, String client) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", address);

        assertThat(resolver.resolve(request)).isEqualTo(client);
    }

    @Test
    void withoutTheProxyHeaderTheRemoteAddressIsUsed() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.1");

        assertThat(resolver.resolve(request)).isEqualTo("192.0.2.1");
    }
}
