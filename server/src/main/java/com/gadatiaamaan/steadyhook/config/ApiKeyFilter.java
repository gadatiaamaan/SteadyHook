package com.gadatiaamaan.steadyhook.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Requires the API key on every /api request. With no key set, the API is open, which suits local use only. */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    private final byte[] expectedHeader;

    public ApiKeyFilter(SteadyHookProperties properties) {
        String apiKey = properties.apiKey();
        this.expectedHeader = apiKey == null || apiKey.isBlank() ? null : bytes("Bearer " + apiKey);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return expectedHeader == null || !request.getServletPath().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        // isEqual takes the same time wherever the keys differ, so timing reveals nothing about the right one.
        if (header != null && MessageDigest.isEqual(expectedHeader, bytes(header))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"status\":401,\"detail\":\"A valid API key is required.\"}");
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
