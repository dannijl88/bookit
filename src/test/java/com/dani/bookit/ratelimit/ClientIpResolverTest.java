package com.dani.bookit.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    @Test
    void returnsRemoteAddress_byDefault_ignoringForgedXff(){

        MockHttpServletRequest request = request("203.0.113.9", "6.6.6.6", null);

        ClientIpResolver resolver = resolver("REMOTE_ADDR", 1);

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void returnsRemoteAddress_whenStrategyIsMissingOrInvalid(){

        MockHttpServletRequest request = request("203.0.113.9", "6.6.6.6", null);

        assertThat(resolver(null, 1).resolve(request)).isEqualTo("203.0.113.9");
        assertThat(resolver("NOT_A_STRATEGY", 1).resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void returnsCfConnectingIp_whenStrategyIsCfConnectingIp(){

        MockHttpServletRequest request = request("10.0.0.1", "6.6.6.6", "198.51.100.7");

        assertThat(resolver("CF_CONNECTING_IP", 1).resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void ignoresForgedXff_whenStrategyIsCfConnectingIpAndCfHeaderIsMissing(){

        MockHttpServletRequest request = request("10.0.0.1", "6.6.6.6", null);

        assertThat(resolver("CF_CONNECTING_IP", 1).resolve(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void fallsBackToRemoteAddress_whenCfHeaderIsBlank(){

        MockHttpServletRequest request = request("10.0.0.1", null, "   ");

        assertThat(resolver("CF_CONNECTING_IP", 1).resolve(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void returnsRightmostXffEntry_whenOneTrustedProxy(){

        MockHttpServletRequest request = request("10.0.0.1", "6.6.6.6, 198.51.100.7", null);

        assertThat(resolver("XFF_RIGHTMOST", 1).resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void ignoresForgedLeftEntries_whenCountingFromTheRight(){

        MockHttpServletRequest request = request("10.0.0.1", "6.6.6.6, 198.51.100.7, 10.0.0.1", null);

        assertThat(resolver("XFF_RIGHTMOST", 2).resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void fallsBackToRemoteAddress_whenXffHasFewerEntriesThanTrustedProxies(){

        MockHttpServletRequest request = request("10.0.0.1", "198.51.100.7", null);

        assertThat(resolver("XFF_RIGHTMOST", 2).resolve(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void fallsBackToRemoteAddress_whenTrustedProxyCountIsInvalid(){

        MockHttpServletRequest request = request("10.0.0.1", "6.6.6.6, 198.51.100.7", null);

        assertThat(resolver("XFF_RIGHTMOST", 0).resolve(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void trimsEntriesAndSkipsBlankOnes_whenReadingXff(){

        MockHttpServletRequest request = request("10.0.0.1", " 6.6.6.6 , 198.51.100.7 , ", null);

        assertThat(resolver("XFF_RIGHTMOST", 1).resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void acceptsStrategyCaseInsensitively(){

        MockHttpServletRequest request = request("10.0.0.1", null, "198.51.100.7");

        assertThat(resolver(" cf_connecting_ip ", 1).resolve(request)).isEqualTo("198.51.100.7");
    }

    private ClientIpResolver resolver(String strategy, int trustedProxyCount){
        return new ClientIpResolver(strategy, trustedProxyCount);
    }

    private MockHttpServletRequest request(String remoteAddr, String forwardedFor, String cfConnectingIp){
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        if (cfConnectingIp != null) {
            request.addHeader("CF-Connecting-IP", cfConnectingIp);
        }
        return request;
    }
}
