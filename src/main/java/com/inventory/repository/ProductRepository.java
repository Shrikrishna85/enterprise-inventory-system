package com.inventory.repository;

import com.inventory.model.Product;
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

@Repository
public class ProductRepository {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final RowMapper<Product> productRowMapper = new ProductRowMapper();

    public List<Product> findAll() {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id " +
                "WHERE p.is_active = TRUE ORDER BY p.created_at DESC";
        return jdbcTemplate.query(sql, productRowMapper);
    }

    public List<Product> findAllWithInactive() {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id " +
                "ORDER BY p.created_at DESC";
        return jdbcTemplate.query(sql, productRowMapper);
    }

    public Optional<Product> findById(Long id) {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id WHERE p.id = ?";
        try {
            Product product = jdbcTemplate.queryForObject(sql, productRowMapper, id);
            return Optional.ofNullable(product);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Optional<Product> findByIdForUpdate(Long id) {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id WHERE p.id = ? FOR UPDATE";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, productRowMapper, id));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Optional<Product> findBySku(String sku) {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id WHERE p.sku = ?";
        try {
            Product product = jdbcTemplate.queryForObject(sql, productRowMapper, sku);
            return Optional.ofNullable(product);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public List<Product> findByCategoryId(Long categoryId) {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id " +
                "WHERE p.category_id = ? AND p.is_active = TRUE " +
                "ORDER BY p.created_at DESC";
        return jdbcTemplate.query(sql, productRowMapper, categoryId);
    }

    public List<Product> findLowStockProducts() {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id " +
                "WHERE p.is_active = TRUE AND p.stock_quantity <= p.reorder_level " +
                "ORDER BY p.stock_quantity ASC";
        return jdbcTemplate.query(sql, productRowMapper);
    }

    public Product save(Product product) {
        if (product.getId() == null) {
            return insert(product);
        } else {
            return update(product);
        }
    }

    private Product insert(Product product) {
        String sql = "INSERT INTO products (sku, name, description, category_id, unit_price, " +
                "cost_price, stock_quantity, reorder_level, max_stock_level, barcode, " +
                "weight_kg, dimensions, is_active, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        product.setCreatedAt(LocalDateTime.now());
        product.setUpdatedAt(LocalDateTime.now());

        jdbcTemplate.update(sql,
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getCategoryId(),
                product.getUnitPrice(),
                product.getCostPrice(),
                product.getStockQuantity(),
                product.getReorderLevel(),
                product.getMaxStockLevel(),
                product.getBarcode(),
                product.getWeightKg(),
                product.getDimensions(),
                product.getActive(),
                product.getCreatedAt(),
                product.getUpdatedAt());

        // Get the generated ID
        Long id = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        product.setId(id);
        return product;
    }

    private Product update(Product product) {
        String sql = "UPDATE products SET sku = ?, name = ?, description = ?, category_id = ?, " +
                "unit_price = ?, cost_price = ?, stock_quantity = ?, reorder_level = ?, " +
                "max_stock_level = ?, barcode = ?, weight_kg = ?, dimensions = ?, " +
                "is_active = ?, updated_at = ? WHERE id = ?";

        product.setUpdatedAt(LocalDateTime.now());

        jdbcTemplate.update(sql,
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getCategoryId(),
                product.getUnitPrice(),
                product.getCostPrice(),
                product.getStockQuantity(),
                product.getReorderLevel(),
                product.getMaxStockLevel(),
                product.getBarcode(),
                product.getWeightKg(),
                product.getDimensions(),
                product.getActive(),
                product.getUpdatedAt(),
                product.getId());

        return product;
    }

    public void deleteById(Long id) {
        String sql = "UPDATE products SET is_active = FALSE, updated_at = ? WHERE id = ?";
        jdbcTemplate.update(sql, LocalDateTime.now(), id);
    }

    public void addInventoryTransaction(Long productId, String transactionType, int quantity,
                                        String referenceType, Long referenceId, Long userId, String notes) {
        String sql = "INSERT INTO inventory_transactions " +
                "(product_id, transaction_type, quantity, reference_type, reference_id, user_id, notes) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, productId, transactionType, quantity, referenceType, referenceId, userId, notes);
    }

    public List<Product> searchByNameOrSku(String searchTerm) {
        String sql = "SELECT p.*, c.name as category_name FROM products p " +
                "JOIN categories c ON p.category_id = c.id " +
                "WHERE (p.name LIKE ? OR p.sku LIKE ?) AND p.is_active = TRUE " +
                "ORDER BY p.created_at DESC";
        return jdbcTemplate.query(sql, productRowMapper, 
                "%" + searchTerm + "%", "%" + searchTerm + "%");
    }

    // Analytics methods
    public BigDecimal getTotalInventoryValue() {
        String sql = "SELECT COALESCE(SUM(stock_quantity * unit_price), 0) FROM products WHERE is_active = TRUE";
        return jdbcTemplate.queryForObject(sql, BigDecimal.class);
    }

    private static class ProductRowMapper implements RowMapper<Product> {
        @Override
        public Product mapRow(ResultSet rs, int rowNum) throws SQLException {
            Product product = new Product();
            product.setId(rs.getLong("id"));
            product.setSku(rs.getString("sku"));
            product.setName(rs.getString("name"));
            product.setDescription(rs.getString("description"));
            product.setCategoryId(rs.getLong("category_id"));
            product.setCategoryName(rs.getString("category_name"));
            product.setUnitPrice(rs.getBigDecimal("unit_price"));
            product.setCostPrice(rs.getBigDecimal("cost_price"));
            product.setStockQuantity(rs.getInt("stock_quantity"));
            product.setReorderLevel(rs.getInt("reorder_level"));
            product.setMaxStockLevel(rs.getInt("max_stock_level"));
            product.setBarcode(rs.getString("barcode"));
            product.setWeightKg(rs.getBigDecimal("weight_kg"));
            product.setDimensions(rs.getString("dimensions"));
            product.setActive(rs.getBoolean("is_active"));
            product.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
            product.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
            return product;
        }
    }
}