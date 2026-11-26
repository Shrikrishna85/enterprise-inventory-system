package com.inventory.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import com.inventory.model.User;
import com.inventory.repository.UserRepository;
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
    private final UserRepository userRepository;

    public CsrfFilter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getServletPath();
        boolean apiRequest = API_PREFIXES.stream()
                .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + "/"));
        boolean loginRequest = "/auth/login".equals(path);
        if (apiRequest && !loginRequest) {
            HttpSession session = request.getSession(false);
            Object sessionUser = session == null ? null : session.getAttribute("user");
            if (!(sessionUser instanceof User user) || user.getId() == null) {
                writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required");
                return;
            }

            User currentUser = userRepository.findById(user.getId())
                    .filter(User::isActive)
                    .orElse(null);
            if (currentUser == null) {
                session.invalidate();
                writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Account is inactive");
                return;
            }
            session.setAttribute("user", currentUser);

            if (!SAFE_METHODS.contains(request.getMethod())) {
                Object expected = session.getAttribute("csrfToken");
                String supplied = request.getHeader("X-CSRF-TOKEN");
                if (!(expected instanceof String token) || supplied == null
                        || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8))) {
                    writeError(response, HttpServletResponse.SC_FORBIDDEN, "Invalid CSRF token");
                    return;
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"success\":false,\"message\":\"" + message + "\"}");
    }
}
