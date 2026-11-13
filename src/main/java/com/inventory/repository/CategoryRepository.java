package com.inventory.repository;

import com.inventory.model.Category;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.dao.EmptyResultDataAccessException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class CategoryRepository {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final RowMapper<Category> categoryRowMapper = new CategoryRowMapper();

    public List<Category> findAll() {
        String sql = "SELECT * FROM categories WHERE is_active = TRUE ORDER BY name ASC";
        return jdbcTemplate.query(sql, categoryRowMapper);
    }

    public List<Category> findAllWithInactive() {
        String sql = "SELECT * FROM categories ORDER BY name ASC";
        return jdbcTemplate.query(sql, categoryRowMapper);
    }

    public Optional<Category> findById(Long id) {
        String sql = "SELECT * FROM categories WHERE id = ?";
        try {
            Category category = jdbcTemplate.queryForObject(sql, categoryRowMapper, id);
            return Optional.ofNullable(category);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Optional<Category> findByName(String name) {
        String sql = "SELECT * FROM categories WHERE name = ?";
        try {
            Category category = jdbcTemplate.queryForObject(sql, categoryRowMapper, name);
            return Optional.ofNullable(category);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public Category save(Category category) {
        if (category.getId() == null) {
            return insert(category);
        } else {
            return update(category);
        }
    }

    private Category insert(Category category) {
        String sql = "INSERT INTO categories (name, description, is_active, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?)";

        category.setCreatedAt(LocalDateTime.now());
        category.setUpdatedAt(LocalDateTime.now());

        jdbcTemplate.update(sql,
                category.getName(),
                category.getDescription(),
                category.getActive(),
                category.getCreatedAt(),
                category.getUpdatedAt());

        // Get the generated ID
        Long id = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        category.setId(id);
        return category;
    }

    private Category update(Category category) {
        String sql = "UPDATE categories SET name = ?, description = ?, is_active = ?, updated_at = ? WHERE id = ?";

        category.setUpdatedAt(LocalDateTime.now());

        jdbcTemplate.update(sql,
                category.getName(),
                category.getDescription(),
                category.getActive(),
                category.getUpdatedAt(),
                category.getId());

        return category;
    }

    public void deleteById(Long id) {
        String sql = "UPDATE categories SET is_active = FALSE, updated_at = ? WHERE id = ?";
        jdbcTemplate.update(sql, LocalDateTime.now(), id);
    }

    private static class CategoryRowMapper implements RowMapper<Category> {
        @Override
        public Category mapRow(ResultSet rs, int rowNum) throws SQLException {
            Category category = new Category();
            category.setId(rs.getLong("id"));
            category.setName(rs.getString("name"));
            category.setDescription(rs.getString("description"));
            category.setActive(rs.getBoolean("is_active"));
            category.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
            category.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
            return category;
        }
    }
}