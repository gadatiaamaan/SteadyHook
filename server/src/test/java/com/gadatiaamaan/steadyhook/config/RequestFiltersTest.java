package com.gadatiaamaan.steadyhook.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gadatiaamaan.steadyhook.TestSettings;
import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestFiltersTest {

    private final ApiKeyFilter locked = new ApiKeyFilter(TestSettings.withApiKey("right-key"));

    @Test
    void asksForTheApiKey() throws Exception {
        assertThat(statusAfter(locked, request("/api/events", null))).isEqualTo(401);
        assertThat(statusAfter(locked, request("/api/events", "Bearer wrong-key"))).isEqualTo(401);
        assertThat(statusAfter(locked, request("/api/events", "Bearer right-key"))).isEqualTo(200);
    }

    @Test
    void leavesTheDashboardAndHealthCheckOpen() throws Exception {
        assertThat(statusAfter(locked, request("/index.html", null))).isEqualTo(200);
        assertThat(statusAfter(locked, request("/actuator/health", null))).isEqualTo(200);
    }

    @Test
    void isOpenWhenNoKeyIsSet() throws Exception {
        ApiKeyFilter open = new ApiKeyFilter(TestSettings.withApiKey(""));

        assertThat(statusAfter(open, request("/api/events", null))).isEqualTo(200);
    }

    @Test
    void turnsAwayOversizedRequests() throws Exception {
        MockHttpServletRequest large = request("/api/events", null);
        large.setContent(new byte[RequestSizeFilter.MAX_BYTES + 1]);

        assertThat(statusAfter(new RequestSizeFilter(), large)).isEqualTo(413);
        assertThat(statusAfter(new RequestSizeFilter(), request("/api/events", null))).isEqualTo(200);
    }

    @Test
    void stopsReadingWhenAnUndeclaredBodyIsTooLarge() {
        MockHttpServletRequest undeclared = new MockHttpServletRequest("POST", "/api/events") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        undeclared.setContent(new byte[RequestSizeFilter.MAX_BYTES + 1]);

        assertThatThrownBy(() -> new RequestSizeFilter().doFilter(undeclared, new MockHttpServletResponse(),
                (request, response) -> request.getInputStream().readAllBytes()))
                .isInstanceOf(IOException.class).hasMessageContaining("5 MB");
    }

    private static MockHttpServletRequest request(String path, String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        return request;
    }

    private static int statusAfter(Filter filter, MockHttpServletRequest request) throws ServletException, IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }
}
