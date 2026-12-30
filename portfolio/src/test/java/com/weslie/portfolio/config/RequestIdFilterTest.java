package com.weslie.portfolio.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void createsRequestIdAndMakesItAvailableInMdcForTheWholeRequest() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/public/projects");
        var response = new MockHttpServletResponse();
        String[] observedRequestId = new String[1];

        FilterChain chain = (servletRequest, servletResponse) -> {
            observedRequestId[0] = MDC.get(RequestIdFilter.MDC_KEY);
            assertNotNull(observedRequestId[0]);
            assertEquals(observedRequestId[0],
                    ((MockHttpServletResponse) servletResponse).getHeader(RequestIdFilter.HEADER));
            assertEquals(observedRequestId[0],
                    servletRequest.getAttribute(RequestIdFilter.ATTRIBUTE));
        };

        filter.doFilter(request, response, chain);

        assertNotNull(observedRequestId[0]);
        assertDoesNotThrow(() -> UUID.fromString(observedRequestId[0]));
        assertEquals(observedRequestId[0], response.getHeader(RequestIdFilter.HEADER));
        assertNull(MDC.get(RequestIdFilter.MDC_KEY));
    }

    @Test
    void doesNotTrustClientRequestIdAndRestoresPreviousMdcValue() throws Exception {
        String previousRequestId = "outer-request-context";
        MDC.put(RequestIdFilter.MDC_KEY, previousRequestId);

        var request = new MockHttpServletRequest("GET", "/api/v1/public/projects");
        request.addHeader(RequestIdFilter.HEADER, "client-supplied-value");
        var response = new MockHttpServletResponse();
        String[] observedRequestId = new String[1];

        FilterChain chain = (servletRequest, servletResponse) ->
                observedRequestId[0] = MDC.get(RequestIdFilter.MDC_KEY);

        filter.doFilter(request, response, chain);

        assertNotNull(observedRequestId[0]);
        assertNotEquals("client-supplied-value", observedRequestId[0]);
        assertNotEquals(previousRequestId, observedRequestId[0]);
        assertEquals(previousRequestId, MDC.get(RequestIdFilter.MDC_KEY));
    }
}
