package com.inventory.controller;

import com.inventory.model.Order;
import com.inventory.model.User;
import com.inventory.service.OrderService;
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
@RequestMapping("/orders")
public class OrderController {

    @Autowired
    private OrderService orderService;

    // Helper method to check authentication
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
    public ResponseEntity<Map<String, Object>> getAllOrders(HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        User user = getAuthenticatedUser(request);
        List<Order> orders;

        // Admin sees all orders, staff sees only their orders
        if (user.isAdmin()) {
            orders = orderService.getAllOrders();
        } else {
            orders = orderService.getOrdersByUserId(user.getId());
        }

        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", orders
        ));
    }

    @GetMapping("/recent")
    public ResponseEntity<Map<String, Object>> getRecentOrders(@RequestParam(name = "limit", defaultValue = "10") int limit, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        limit = Math.min(Math.max(limit, 1), 50);
        User user = getAuthenticatedUser(request);
        List<Order> orders = user.isAdmin()
                ? orderService.getRecentOrders(limit)
                : orderService.getOrdersByUserId(user.getId()).stream().limit(limit).toList();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", orders
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getOrderById(@PathVariable("id") Long id, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        User user = getAuthenticatedUser(request);
        return orderService.getOrderById(id)
                .map(order -> {
                    // Check if user can view this order
                    if (!user.isAdmin() && !order.getUserId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                                "success", false, "message", "Access denied"
                        ));
                    }
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "data", order
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Order not found"
                )));
    }

    @GetMapping("/number/{orderNumber}")
    public ResponseEntity<?> getOrderByNumber(@PathVariable("orderNumber") String orderNumber, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        User user = getAuthenticatedUser(request);
        return orderService.getOrderByNumber(orderNumber)
                .map(order -> {
                    // Check if user can view this order
                    if (!user.isAdmin() && !order.getUserId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                                "success", false, "message", "Access denied"
                        ));
                    }
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "data", order
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Order not found"
                )));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<Map<String, Object>> getOrdersByStatus(@PathVariable("status") Order.Status status, HttpServletRequest request) {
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

        List<Order> orders = orderService.getOrdersByStatus(status);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", orders
        ));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createOrder(@RequestBody Order order, HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        User user = getAuthenticatedUser(request);
        
        // Set the user ID
        order.setUserId(user.getId());
        
        // Validation
        if (order.getCustomerName() == null || order.getCustomerName().trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "Customer name is required"
            ));
        }
        
        if (order.getOrderItems() == null || order.getOrderItems().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false, "message", "At least one order item is required"
            ));
        }

        try {
            Order savedOrder = orderService.createOrder(order);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                    "success", true,
                    "message", "Order created successfully",
                    "data", savedOrder
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", e.getMessage()
            ));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> updateOrder(@PathVariable("id") Long id, @RequestBody Order order, HttpServletRequest request) {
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

        return orderService.getOrderById(id)
                .map(existingOrder -> {
                    order.setId(id);
                    Order savedOrder = orderService.updateOrder(order);
                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "message", "Order updated successfully",
                            "data", savedOrder
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Order not found"
                )));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateOrderStatus(@PathVariable("id") Long id, 
                                                                  @RequestBody Map<String, String> payload, 
                                                                  HttpServletRequest request) {
        if (!requireAuth(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false, "message", "Authentication required"
            ));
        }

        User user = getAuthenticatedUser(request);
        
        return orderService.getOrderById(id)
                .map(order -> {
                    // Check permission
                    if (!user.isAdmin() && !order.getUserId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                                "success", false, "message", "Access denied"
                        ));
                    }

                    String statusStr = payload.get("status");
                    if (statusStr == null) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", "Status is required"
                        ));
                    }

                    try {
                        Order.Status newStatus = Order.Status.valueOf(statusStr.toUpperCase());
                        if (newStatus == Order.Status.REFUNDED && !user.isAdmin()) {
                            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                                    "success", false, "message", "Admin access required to refund an order"
                            ));
                        }
                        orderService.updateOrderStatus(id, newStatus);
                        
                        // Reload order
                        Order updatedOrder = orderService.getOrderById(id).orElse(order);
                        return ResponseEntity.ok(Map.of(
                                "success", true,
                                "message", "Order status updated successfully",
                                "data", updatedOrder
                        ));
                    } catch (IllegalArgumentException e) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", e.getMessage()
                        ));
                    }
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Order not found"
                )));
    }

    @PatchMapping("/{id}/payment-status")
    public ResponseEntity<?> updatePaymentStatus(@PathVariable("id") Long id, 
                                                                    @RequestBody Map<String, String> payload, 
                                                                    HttpServletRequest request) {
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

        return orderService.getOrderById(id)
                .map(order -> {
                    String statusStr = payload.get("paymentStatus");
                    if (statusStr == null) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", "Payment status is required"
                        ));
                    }

                    try {
                        Order.PaymentStatus newStatus = Order.PaymentStatus.valueOf(statusStr.toUpperCase());
                        orderService.updatePaymentStatus(id, newStatus);
                        
                        // Reload order
                        Order updatedOrder = orderService.getOrderById(id).orElse(order);
                        return ResponseEntity.ok(Map.of(
                                "success", true,
                                "message", "Payment status updated successfully",
                                "data", updatedOrder
                        ));
                    } catch (IllegalArgumentException e) {
                        return ResponseEntity.badRequest().body(Map.of(
                                "success", false, "message", "Invalid payment status value"
                        ));
                    }
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                        "success", false, "message", "Order not found"
                )));
    }

    // ==================== ANALYTICS ENDPOINTS ====================

    @GetMapping("/analytics/revenue")
    public ResponseEntity<Map<String, Object>> getTotalRevenue(HttpServletRequest request) {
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

        BigDecimal totalRevenue = orderService.getTotalRevenue();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "totalRevenue", totalRevenue
        ));
    }

    @GetMapping("/analytics/monthly-revenue")
    public ResponseEntity<Map<String, Object>> getMonthlyRevenue(HttpServletRequest request) {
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

        List<Object[]> monthlyData = orderService.getMonthlyRevenue();
        List<Map<String, Object>> formattedData = monthlyData.stream().map(row -> {
            Map<String, Object> map = new HashMap<>();
            map.put("month", row[0]);
            map.put("orderCount", row[1]);
            map.put("revenue", row[2]);
            return map;
        }).toList();

        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", formattedData
        ));
    }

    @GetMapping("/analytics/by-status")
    public ResponseEntity<Map<String, Object>> getOrdersByStatusAnalytics(HttpServletRequest request) {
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

        List<Object[]> statusData = orderService.getOrdersByStatus();
        List<Map<String, Object>> formattedData = statusData.stream().map(row -> {
            Map<String, Object> map = new HashMap<>();
            map.put("status", row[0]);
            map.put("count", row[1]);
            map.put("totalValue", row[2]);
            return map;
        }).toList();

        return ResponseEntity.ok(Map.of(
                "success", true,
                "data", formattedData
        ));
    }

    @GetMapping("/analytics/top-products")
    public ResponseEntity<Map<String, Object>> getTopSellingProducts(HttpServletRequest request) {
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
        List<Object[]> rows = orderService.getTopSellingProducts();
        List<Map<String, Object>> data = new java.util.ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = new HashMap<>();
            row.put("rank", i + 1);
            row.put("name", rows.get(i)[0]);
            row.put("unitsSold", rows.get(i)[1]);
            row.put("revenue", rows.get(i)[2]);
            data.add(row);
        }
        return ResponseEntity.ok(Map.of("success", true, "data", data));
    }

    @GetMapping("/analytics/by-category")
    public ResponseEntity<Map<String, Object>> getRevenueByCategory(HttpServletRequest request) {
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
        List<Map<String, Object>> data = orderService.getRevenueByCategory().stream().map(row -> {
            Map<String, Object> item = new HashMap<>();
            item.put("category", row[0]);
            item.put("revenue", row[1]);
            return item;
        }).toList();
        return ResponseEntity.ok(Map.of("success", true, "data", data));
    }

    @GetMapping("/analytics/staff-performance")
    public ResponseEntity<Map<String, Object>> getStaffPerformance(HttpServletRequest request) {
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
        List<Map<String, Object>> data = orderService.getStaffPerformance().stream().map(row -> {
            Map<String, Object> item = new HashMap<>();
            item.put("name", row[0]);
            item.put("ordersProcessed", row[1]);
            item.put("totalSales", row[2]);
            return item;
        }).toList();
        return ResponseEntity.ok(Map.of("success", true, "data", data));
    }
}