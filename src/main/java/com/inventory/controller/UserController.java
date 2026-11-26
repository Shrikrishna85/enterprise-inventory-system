package com.inventory.controller;

import com.inventory.model.User;
import com.inventory.repository.UserRepository;
import com.inventory.service.AuthService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/users")
public class UserController {
    private final UserRepository userRepository;
    private final AuthService authService;

    public UserController(UserRepository userRepository, AuthService authService) {
        this.userRepository = userRepository;
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getUsers(HttpServletRequest request) {
        ResponseEntity<Map<String, Object>> access = requireAdmin(request);
        if (access != null) {
            return access;
        }

        List<Map<String, Object>> users = userRepository.findAll().stream()
                .map(UserController::userResponse)
                .toList();
        return ResponseEntity.ok(Map.of("success", true, "data", users));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createUser(@RequestBody Map<String, String> data,
                                                           HttpServletRequest request) {
        ResponseEntity<Map<String, Object>> access = requireAdmin(request);
        if (access != null) {
            return access;
        }

        String username = data.get("username");
        String email = data.get("email");
        String fullName = data.get("fullName");
        String password = data.get("password");
        String roleName = data.getOrDefault("role", "STAFF");
        if (username == null || username.isBlank() || email == null || email.isBlank()
                || fullName == null || fullName.isBlank() || password == null || password.length() < 8) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Username, email, full name, and a password of at least 8 characters are required"
            ));
        }

        User.Role role;
        try {
            role = User.Role.valueOf(roleName.toUpperCase());
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Role must be ADMIN or STAFF"
            ));
        }

        User user = new User();
        user.setUsername(username.trim());
        user.setEmail(email.trim());
        user.setFullName(fullName.trim());
        user.setRole(role);
        user.setActive(true);
        try {
            User saved = authService.registerUser(user, password);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                    "success", true,
                    "message", "User created successfully",
                    "data", userResponse(saved)
            ));
        } catch (DuplicateKeyException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "success", false, "message", "Username or email is already in use"
            ));
        }
    }

    @PatchMapping("/{id}/active")
    public ResponseEntity<?> setActive(@PathVariable("id") Long id,
                                                          @RequestBody Map<String, Boolean> data,
                                                          HttpServletRequest request) {
        ResponseEntity<Map<String, Object>> access = requireAdmin(request);
        if (access != null) {
            return access;
        }
        Boolean active = data.get("active");
        if (active == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Active status is required"
            ));
        }

        return userRepository.findById(id)
                .map(user -> {
                    HttpSession session = request.getSession(false);
                    User currentUser = (User) session.getAttribute("user");
                    if (!active && currentUser.getId().equals(id)) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", "You cannot deactivate your own account"
                        ));
                    }
                    user.setActive(active);
                    User saved = userRepository.save(user);
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "message", "User status updated",
                            "data", userResponse(saved)
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "User not found"
                )));
    }

    private ResponseEntity<Map<String, Object>> requireAdmin(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        User user = session == null ? null : (User) session.getAttribute("user");
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }
        if (!user.isAdmin()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false, "message", "Admin access required"
            ));
        }
        return null;
    }

    private static Map<String, Object> userResponse(User user) {
        Map<String, Object> response = new HashMap<>();
        response.put("id", user.getId());
        response.put("username", user.getUsername());
        response.put("email", user.getEmail());
        response.put("fullName", user.getFullName());
        response.put("role", user.getRole().name());
        response.put("active", user.isActive());
        response.put("lastLoginAt", user.getLastLoginAt());
        response.put("createdAt", user.getCreatedAt());
        return response;
    }
}
