package com.inventory.repository;

import com.inventory.model.Order;
import com.inventory.model.OrderItem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.dao.EmptyResultDataAccessException;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.format.DateTimeFormatter;

@Repository
public class OrderRepository {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final RowMapper<Order> orderRowMapper = new OrderRowMapper();

    public List<Order> findAll() {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id ORDER BY o.ordered_at DESC";
        return jdbcTemplate.query(sql, orderRowMapper);
    }

    public List<Order> findByUserId(Long userId) {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id WHERE o.user_id = ? ORDER BY o.ordered_at DESC";
        return jdbcTemplate.query(sql, orderRowMapper, userId);
    }

    public List<Order> findByStatus(Order.Status status) {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id WHERE o.status = ? ORDER BY o.ordered_at DESC";
        return jdbcTemplate.query(sql, orderRowMapper, status.name());
    }

    public Optional<Order> findById(Long id) {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id WHERE o.id = ?";
        try {
            Order order = jdbcTemplate.queryForObject(sql, orderRowMapper, id);
            return Optional.ofNullable(order);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Optional<Order> findByIdForUpdate(Long id) {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id WHERE o.id = ? FOR UPDATE";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, orderRowMapper, id));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Optional<Order> findByOrderNumber(String orderNumber) {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id WHERE o.order_number = ?";
        try {
            Order order = jdbcTemplate.queryForObject(sql, orderRowMapper, orderNumber);
            return Optional.ofNullable(order);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Order save(Order order) {
        if (order.getId() == null) {
            return insert(order);
        } else {
            return update(order);
        }
    }

    private Order insert(Order order) {
        String sql = "INSERT INTO orders (order_number, user_id, customer_name, customer_email, " +
                "customer_phone, shipping_address, billing_address, status, payment_status, " +
                "subtotal, tax_amount, shipping_cost, discount_amount, total_amount, notes, " +
                "ordered_at, confirmed_at, shipped_at, delivered_at, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        order.setOrderedAt(LocalDateTime.now());
        order.setCreatedAt(LocalDateTime.now());
        order.setUpdatedAt(LocalDateTime.now());

        // Generate order number if not provided
        if (order.getOrderNumber() == null) {
            String orderNumber = "ORD-" + LocalDateTime.now().format(DateTimeFormatter.BASIC_ISO_DATE) +
                    "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            order.setOrderNumber(orderNumber);
        }

        jdbcTemplate.update(sql,
                order.getOrderNumber(),
                order.getUserId(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                order.getShippingAddress(),
                order.getBillingAddress(),
                order.getStatus().name(),
                order.getPaymentStatus().name(),
                order.getSubtotal(),
                order.getTaxAmount(),
                order.getShippingCost(),
                order.getDiscountAmount(),
                order.getTotalAmount(),
                order.getNotes(),
                order.getOrderedAt(),
                order.getConfirmedAt(),
                order.getShippedAt(),
                order.getDeliveredAt(),
                order.getCreatedAt(),
                order.getUpdatedAt());

        // Get the generated ID
        Long id = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        order.setId(id);
        return order;
    }

    private Order update(Order order) {
        String sql = "UPDATE orders SET user_id = ?, customer_name = ?, customer_email = ?, " +
                "customer_phone = ?, shipping_address = ?, billing_address = ?, status = ?, " +
                "payment_status = ?, subtotal = ?, tax_amount = ?, shipping_cost = ?, " +
                "discount_amount = ?, total_amount = ?, notes = ?, ordered_at = ?, " +
                "confirmed_at = ?, shipped_at = ?, delivered_at = ?, updated_at = ? " +
                "WHERE id = ?";

        order.setUpdatedAt(LocalDateTime.now());

        jdbcTemplate.update(sql,
                order.getUserId(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                order.getShippingAddress(),
                order.getBillingAddress(),
                order.getStatus().name(),
                order.getPaymentStatus().name(),
                order.getSubtotal(),
                order.getTaxAmount(),
                order.getShippingCost(),
                order.getDiscountAmount(),
                order.getTotalAmount(),
                order.getNotes(),
                order.getOrderedAt(),
                order.getConfirmedAt(),
                order.getShippedAt(),
                order.getDeliveredAt(),
                order.getUpdatedAt(),
                order.getId());

        return order;
    }

    public void addOrderItem(OrderItem item) {
        String sql = "INSERT INTO order_items (order_id, product_id, quantity, unit_price, discount, line_total, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update(sql,
                item.getOrderId(),
                item.getProductId(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getDiscount(),
                item.getLineTotal(),
                now,
                now);
    }

    public List<OrderItem> findOrderItemsByOrderId(Long orderId) {
        String sql = "SELECT oi.*, p.name as product_name FROM order_items oi " +
                "JOIN products p ON oi.product_id = p.id WHERE oi.order_id = ? " +
                "ORDER BY oi.created_at ASC";
        return jdbcTemplate.query(sql, new OrderItemRowMapper(), orderId);
    }

    public void deleteOrderItemsByOrderId(Long orderId) {
        String sql = "DELETE FROM order_items WHERE order_id = ?";
        jdbcTemplate.update(sql, orderId);
    }

    // Analytics methods
    public BigDecimal getTotalRevenue() {
        String sql = "SELECT COALESCE(SUM(total_amount), 0) FROM orders WHERE payment_status = 'PAID'";
        return jdbcTemplate.queryForObject(sql, BigDecimal.class);
    }

    public List<Order> getRecentOrders(int limit) {
        String sql = "SELECT o.*, u.full_name as created_by FROM orders o " +
                "JOIN users u ON o.user_id = u.id ORDER BY o.ordered_at DESC LIMIT ?";
        return jdbcTemplate.query(sql, orderRowMapper, limit);
    }

    public List<Object[]> getMonthlyRevenue() {
        String sql = "SELECT DATE_FORMAT(ordered_at, '%Y-%m') AS month, " +
                "COUNT(*) AS order_count, " +
                "COALESCE(SUM(total_amount), 0) AS revenue " +
                "FROM orders WHERE payment_status = 'PAID' " +
                "GROUP BY DATE_FORMAT(ordered_at, '%Y-%m') " +
                "ORDER BY month DESC LIMIT 12";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new Object[]{
                rs.getString("month"),
                rs.getInt("order_count"),
                rs.getBigDecimal("revenue")
        });
    }

    public List<Object[]> getOrdersByStatus() {
        String sql = "SELECT status, COUNT(*) AS count, COALESCE(SUM(total_amount), 0) AS total_value " +
                "FROM orders GROUP BY status ORDER BY count DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new Object[]{
                rs.getString("status"),
                rs.getInt("count"),
                rs.getBigDecimal("total_value")
        });
    }

    public List<Object[]> getTopSellingProducts() {
        String sql = "SELECT p.name, SUM(oi.quantity) AS units_sold, " +
                "COALESCE(SUM(oi.line_total), 0) AS revenue " +
                "FROM order_items oi JOIN products p ON p.id = oi.product_id " +
                "JOIN orders o ON o.id = oi.order_id WHERE o.payment_status = 'PAID' " +
                "GROUP BY p.id, p.name ORDER BY units_sold DESC LIMIT 10";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new Object[]{
                rs.getString("name"), rs.getInt("units_sold"), rs.getBigDecimal("revenue")
        });
    }

    public List<Object[]> getRevenueByCategory() {
        String sql = "SELECT c.name AS category, COALESCE(SUM(oi.line_total), 0) AS revenue " +
                "FROM order_items oi JOIN products p ON p.id = oi.product_id " +
                "JOIN categories c ON c.id = p.category_id JOIN orders o ON o.id = oi.order_id " +
                "WHERE o.payment_status = 'PAID' GROUP BY c.id, c.name ORDER BY revenue DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new Object[]{
                rs.getString("category"), rs.getBigDecimal("revenue")
        });
    }

    public List<Object[]> getStaffPerformance() {
        String sql = "SELECT u.full_name, COUNT(o.id) AS orders_processed, " +
                "COALESCE(SUM(o.total_amount), 0) AS total_sales FROM users u " +
                "LEFT JOIN orders o ON u.id = o.user_id " +
                "AND o.status IN ('CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED') " +
                "WHERE u.role = 'STAFF' AND u.is_active = TRUE " +
                "GROUP BY u.id, u.full_name ORDER BY orders_processed DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new Object[]{
                rs.getString("full_name"), rs.getInt("orders_processed"), rs.getBigDecimal("total_sales")
        });
    }

    private static class OrderRowMapper implements RowMapper<Order> {
        @Override
        public Order mapRow(ResultSet rs, int rowNum) throws SQLException {
            Order order = new Order();
            order.setId(rs.getLong("id"));
            order.setOrderNumber(rs.getString("order_number"));
            order.setUserId(rs.getLong("user_id"));
            order.setCustomerName(rs.getString("customer_name"));
            order.setCustomerEmail(rs.getString("customer_email"));
            order.setCustomerPhone(rs.getString("customer_phone"));
            order.setShippingAddress(rs.getString("shipping_address"));
            order.setBillingAddress(rs.getString("billing_address"));
            order.setStatus(Order.Status.valueOf(rs.getString("status")));
            order.setPaymentStatus(Order.PaymentStatus.valueOf(rs.getString("payment_status")));
            order.setSubtotal(rs.getBigDecimal("subtotal"));
            order.setTaxAmount(rs.getBigDecimal("tax_amount"));
            order.setShippingCost(rs.getBigDecimal("shipping_cost"));
            order.setDiscountAmount(rs.getBigDecimal("discount_amount"));
            order.setTotalAmount(rs.getBigDecimal("total_amount"));
            order.setNotes(rs.getString("notes"));
            order.setOrderedAt(rs.getObject("ordered_at", LocalDateTime.class));
            order.setConfirmedAt(rs.getObject("confirmed_at", LocalDateTime.class));
            order.setShippedAt(rs.getObject("shipped_at", LocalDateTime.class));
            order.setDeliveredAt(rs.getObject("delivered_at", LocalDateTime.class));
            order.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
            order.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
            order.setCreatedBy(rs.getString("created_by"));
            return order;
        }
    }

    private static class OrderItemRowMapper implements RowMapper<OrderItem> {
        @Override
        public OrderItem mapRow(ResultSet rs, int rowNum) throws SQLException {
            OrderItem item = new OrderItem();
            item.setId(rs.getLong("id"));
            item.setOrderId(rs.getLong("order_id"));
            item.setProductId(rs.getLong("product_id"));
            item.setProductName(rs.getString("product_name"));
            item.setQuantity(rs.getInt("quantity"));
            item.setUnitPrice(rs.getBigDecimal("unit_price"));
            item.setDiscount(rs.getBigDecimal("discount"));
            item.setLineTotal(rs.getBigDecimal("line_total"));
            item.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
            item.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
            return item;
        }
    }
}