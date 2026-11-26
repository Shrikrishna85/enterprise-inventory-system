package com.inventory.controller;

import com.inventory.model.Category;
import com.inventory.model.User;
import com.inventory.repository.CategoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/categories")
public class CategoryController {

    @Autowired
    private CategoryRepository categoryRepository;

    private User getAuthenticatedUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            return (User) session.getAttribute("user");
        }
        return null;
    }

    private boolean requireAuth(HttpServletRequest request) {
        return getAuthenticatedUser(request) != null;
    }

    private boolean isAdmin(HttpServletRequest request) {
        User user = getAuthenticatedUser(request);
        return user != null && user.isAdmin();
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getAllCategories(HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        List<Category> categories = categoryRepository.findAll();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", categories
        ));
    }

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAllCategoriesWithInactive(HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        if (!isAdmin(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false, "message", "Admin access required"
            ));
        }

        List<Category> categories = categoryRepository.findAllWithInactive();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", categories
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getCategoryById(@PathVariable("id") Long id, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        return categoryRepository.findById(id)
                .map(category -> ResponseEntity.ok(Map.of(
                        "success", true,
                        "data", category
                )))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Category not found"
                )));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createCategory(@RequestBody Category category, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        if (!isAdmin(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false, "message", "Admin access required"
            ));
        }

        if (category.getName() == null || category.getName().trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Category name is required"
            ));
        }

        category.setName(category.getName().trim());
        if (categoryRepository.findByName(category.getName()).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Category already exists"
            ));
        }

        if (category.getActive() == null) {
            category.setActive(true);
        }
        Category savedCategory = categoryRepository.save(category);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "success", true,
                "message", "Category created successfully",
                "data", savedCategory
        ));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateCategory(@PathVariable("id") Long id, @RequestBody Category category, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        if (!isAdmin(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false, "message", "Admin access required"
            ));
        }

        if (category.getName() == null || category.getName().trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Category name is required"
            ));
        }

        return categoryRepository.findById(id)
                .map(existingCategory -> {
                    category.setId(id);
                    category.setName(category.getName().trim());
                    if (categoryRepository.findByName(category.getName())
                            .filter(existing -> !existing.getId().equals(id)).isPresent()) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", "Category already exists"
                        ));
                    }
                    if (category.getActive() == null) {
                        category.setActive(existingCategory.getActive());
                    }
                    Category savedCategory = categoryRepository.save(category);
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "message", "Category updated successfully",
                            "data", savedCategory
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Category not found"
                )));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteCategory(@PathVariable("id") Long id, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        if (!isAdmin(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false, "message", "Admin access required"
            ));
        }

        return categoryRepository.findById(id)
                .map(category -> {
                    categoryRepository.deleteById(id);
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "message", "Category deactivated successfully"
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Category not found"
                )));
    }
}