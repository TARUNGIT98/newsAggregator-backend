package com.example.news_aggregator.controller;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientAddressTest {

    @Test
    void usesTheHopTheProxyAddedNotOneTheClientMadeUp() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.1");
        req.addHeader("X-Forwarded-For", "1.1.1.1, 203.0.113.7");
        assertEquals("203.0.113.7", AuthController.clientAddress(req));
    }

    @Test
    void fallsBackToTheSocketAddress() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.1");
        assertEquals("10.0.0.1", AuthController.clientAddress(req));
    }
}
