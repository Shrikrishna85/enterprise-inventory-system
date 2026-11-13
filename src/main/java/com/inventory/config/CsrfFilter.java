package com.inventory.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

@Component
public class CsrfFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> API_PREFIXES = Set.of(
            "/auth", "/products", "/categories", "/orders", "/users"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getServletPath();
        boolean apiRequest = API_PREFIXES.stream().anyMatch(path::startsWith);
        boolean loginRequest = "/auth/login".equals(path);
        if (apiRequest && !loginRequest && !SAFE_METHODS.contains(request.getMethod())) {
            HttpSession session = request.getSession(false);
            Object expected = session == null ? null : session.getAttribute("csrfToken");
            String supplied = request.getHeader("X-CSRF-TOKEN");
            if (!(expected instanceof String token) || supplied == null
                    || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                    supplied.getBytes(StandardCharsets.UTF_8))) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid CSRF token");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
