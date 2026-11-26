package com.inventory.controller;

import com.inventory.model.Product;
import com.inventory.model.Category;
import com.inventory.model.User;
import com.inventory.repository.CategoryRepository;
import com.inventory.service.ProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/products")
public class ProductController {

    @Autowired
    private ProductService productService;

    @Autowired
    private CategoryRepository categoryRepository;

    // Helper method to check authentication and authorization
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
    public ResponseEntity<Map<String, Object>> getAllProducts(HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        List<Product> products = productService.getAllProducts();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", products
        ));
    }

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAllProductsWithInactive(HttpServletRequest request) {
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

        List<Product> products = productService.getAllProductsWithInactive();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", products
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getProductById(@PathVariable("id") Long id, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        return productService.getProductById(id)
                .map(product -> ResponseEntity.ok(Map.of(
                        "success", true,
                        "data", product
                )))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Product not found"
                )));
    }

    @GetMapping("/sku/{sku}")
    public ResponseEntity<Map<String, Object>> getProductBySku(@PathVariable("sku") String sku, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        return productService.getProductBySku(sku)
                .map(product -> ResponseEntity.ok(Map.of(
                        "success", true,
                        "data", product
                )))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Product not found"
                )));
    }

    @GetMapping("/category/{categoryId}")
    public ResponseEntity<Map<String, Object>> getProductsByCategory(@PathVariable("categoryId") Long categoryId, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        List<Product> products = productService.getProductsByCategory(categoryId);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", products
        ));
    }

    @GetMapping("/low-stock")
    public ResponseEntity<Map<String, Object>> getLowStockProducts(HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        List<Product> products = productService.getLowStockProducts();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", products
        ));
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> searchProducts(@RequestParam("q") String q, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        List<Product> products = productService.searchProducts(q);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", products
        ));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createProduct(@RequestBody Product product, HttpServletRequest request) {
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

        // Validation
        if (product.getSku() == null || product.getSku().isBlank()
                || product.getName() == null || product.getName().isBlank()
                || product.getCategoryId() == null || product.getUnitPrice() == null
                || product.getUnitPrice().signum() < 0
                || (product.getCostPrice() != null && product.getCostPrice().signum() < 0)
                || (product.getStockQuantity() != null && product.getStockQuantity() < 0)
                || (product.getReorderLevel() != null && product.getReorderLevel() < 0)
                || (product.getMaxStockLevel() != null && product.getMaxStockLevel() < 0)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Provide a SKU, name, category, and non-negative price and stock values"
            ));
        }

        product.setSku(product.getSku().trim());
        product.setName(product.getName().trim());

        if (productService.getProductBySku(product.getSku()).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "SKU already exists"
            ));
        }
        if (categoryRepository.findById(product.getCategoryId()).filter(Category::getActive).isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "An active category is required"
            ));
        }

        product.setStockQuantity(product.getStockQuantity() == null ? 0 : product.getStockQuantity());
        product.setReorderLevel(product.getReorderLevel() == null ? 10 : product.getReorderLevel());
        product.setMaxStockLevel(product.getMaxStockLevel() == null ? 1000 : product.getMaxStockLevel());
        product.setCostPrice(product.getCostPrice() == null ? BigDecimal.ZERO : product.getCostPrice());
        product.setActive(product.getActive() == null || product.getActive());
        Product savedProduct = productService.saveProductWithAudit(product, getAuthenticatedUser(request).getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "success", true,
                "message", "Product created successfully",
                "data", savedProduct
        ));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateProduct(@PathVariable("id") Long id, @RequestBody Product product, HttpServletRequest request) {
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

        if (product.getSku() == null || product.getSku().isBlank()
                || product.getName() == null || product.getName().isBlank()
                || product.getCategoryId() == null || product.getUnitPrice() == null
                || product.getUnitPrice().signum() < 0
                || (product.getCostPrice() != null && product.getCostPrice().signum() < 0)
                || (product.getStockQuantity() != null && product.getStockQuantity() < 0)
                || (product.getReorderLevel() != null && product.getReorderLevel() < 0)
                || (product.getMaxStockLevel() != null && product.getMaxStockLevel() < 0)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Provide valid product details and non-negative price and stock values"
            ));
        }

        if (categoryRepository.findById(product.getCategoryId()).filter(Category::getActive).isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "An active category is required"
            ));
        }
        product.setSku(product.getSku().trim());
        product.setName(product.getName().trim());

        return productService.getProductById(id)
                .map(existingProduct -> {
                    product.setId(id);
                    if (productService.getProductBySku(product.getSku()).filter(existing ->
                            !existing.getId().equals(id)).isPresent()) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", "SKU already exists"
                        ));
                    }
                    product.setStockQuantity(product.getStockQuantity() == null
                            ? existingProduct.getStockQuantity() : product.getStockQuantity());
                    product.setReorderLevel(product.getReorderLevel() == null
                            ? existingProduct.getReorderLevel() : product.getReorderLevel());
                    product.setMaxStockLevel(product.getMaxStockLevel() == null
                            ? existingProduct.getMaxStockLevel() : product.getMaxStockLevel());
                    product.setCostPrice(product.getCostPrice() == null
                            ? existingProduct.getCostPrice() : product.getCostPrice());
                    product.setActive(product.getActive() == null
                            ? existingProduct.getActive() : product.getActive());
                    Product savedProduct = productService.saveProductWithAudit(
                            product, getAuthenticatedUser(request).getId());
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "message", "Product updated successfully",
                            "data", savedProduct
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Product not found"
                )));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteProduct(@PathVariable("id") Long id, HttpServletRequest request) {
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

        return productService.getProductById(id)
                .map(product -> {
                    productService.deleteProduct(id);
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "message", "Product deactivated successfully"
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Product not found"
                )));
    }

    @GetMapping("/analytics/inventory-value")
    public ResponseEntity<Map<String, Object>> getInventoryValue(HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        BigDecimal totalValue = productService.getTotalInventoryValue();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "totalInventoryValue", totalValue
        ));
    }
}