package com.inventory.config;

import com.inventory.model.User;
import com.inventory.repository.UserRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CsrfFilterTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CsrfFilter filter = new CsrfFilter(userRepository);

    @Test
    void rejectsAndInvalidatesSessionForDeactivatedUser() throws Exception {
        User sessionUser = User.builder().id(9L).role(User.Role.ADMIN).isActive(true).build();
        User disabledUser = User.builder().id(9L).role(User.Role.ADMIN).isActive(false).build();
        MockHttpServletRequest request = apiRequest("GET");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("user", sessionUser);
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();
        when(userRepository.findById(9L)).thenReturn(Optional.of(disabledUser));

        filter.doFilter(request, response, (FilterChain) (req, res) -> chainCalled.set(true));

        assertEquals(401, response.getStatus());
        assertTrue(session.isInvalid());
        assertFalse(chainCalled.get());
        verify(userRepository).findById(9L);
    }

    @Test
    void refreshesSessionRoleAndRequiresCsrfForWrites() throws Exception {
        User sessionUser = User.builder().id(9L).role(User.Role.ADMIN).isActive(true).build();
        User currentUser = User.builder().id(9L).role(User.Role.STAFF).isActive(true).build();
        MockHttpServletRequest request = apiRequest("POST");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("user", sessionUser);
        session.setAttribute("csrfToken", "valid-token");
        request.setSession(session);
        request.addHeader("X-CSRF-TOKEN", "valid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();
        when(userRepository.findById(9L)).thenReturn(Optional.of(currentUser));

        filter.doFilter(request, response, (FilterChain) (req, res) -> {
            chainCalled.set(true);
            assertEquals(User.Role.STAFF, ((User) session.getAttribute("user")).getRole());
        });

        assertEquals(200, response.getStatus());
        assertTrue(chainCalled.get());
    }

    @Test
    void rejectsWriteWithInvalidCsrfToken() throws Exception {
        User user = User.builder().id(9L).role(User.Role.ADMIN).isActive(true).build();
        MockHttpServletRequest request = apiRequest("POST");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("user", user);
        session.setAttribute("csrfToken", "expected-token");
        request.setSession(session);
        request.addHeader("X-CSRF-TOKEN", "wrong-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();
        when(userRepository.findById(9L)).thenReturn(Optional.of(user));

        filter.doFilter(request, response, (FilterChain) (req, res) -> chainCalled.set(true));

        assertEquals(403, response.getStatus());
        assertFalse(chainCalled.get());
    }

    private MockHttpServletRequest apiRequest(String method) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/products");
        request.setContextPath("/api");
        request.setServletPath("/products");
        return request;
    }
}
