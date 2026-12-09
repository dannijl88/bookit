package com.dani.bookit.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    @Test
    void returnsRemoteAddress_whenForwardedHeadersAreNotTrusted(){

        MockHttpServletRequest request = request("203.0.113.9", "198.51.100.7, 10.0.0.1");

        ClientIpResolver resolver = new ClientIpResolver(false);

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void returnsFirstForwardedAddress_whenForwardedHeadersAreTrusted(){

        MockHttpServletRequest request = request("10.0.0.1", "198.51.100.7, 10.0.0.1");

        ClientIpResolver resolver = new ClientIpResolver(true);

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void fallsBackToRemoteAddress_whenForwardedHeaderIsBlank(){

        MockHttpServletRequest request = request("203.0.113.9", "   ");

        ClientIpResolver resolver = new ClientIpResolver(true);

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void fallsBackToRemoteAddress_whenForwardedHeaderIsMissing(){

        MockHttpServletRequest request = request("203.0.113.9", null);

        ClientIpResolver resolver = new ClientIpResolver(true);

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    private MockHttpServletRequest request(String remoteAddr, String forwardedFor){
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }
}
