-- ============================================================================
-- Enterprise Inventory & Order Tracking System - Database Schema
-- Database: MySQL 8.0+ / PostgreSQL 14+
-- ============================================================================

-- Create database (run this first)
CREATE DATABASE IF NOT EXISTS inventory_system
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE inventory_system;

-- ============================================================================
-- TABLE: users (Role-Based Access Control)
-- ============================================================================
CREATE TABLE users (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    role ENUM('ADMIN', 'STAFF') NOT NULL DEFAULT 'STAFF',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    last_login_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_username (username),
    INDEX idx_email (email),
    INDEX idx_role (role),
    INDEX idx_active (is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- TABLE: categories
-- ============================================================================
CREATE TABLE categories (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_name (name),
    INDEX idx_active (is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- TABLE: products
-- ============================================================================
CREATE TABLE products (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    sku VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    category_id BIGINT UNSIGNED NOT NULL,
    unit_price DECIMAL(12, 2) NOT NULL CHECK (unit_price >= 0),
    cost_price DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (cost_price >= 0),
    stock_quantity INT NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    reorder_level INT NOT NULL DEFAULT 10 CHECK (reorder_level >= 0),
    max_stock_level INT NOT NULL DEFAULT 1000 CHECK (max_stock_level >= 0),
    barcode VARCHAR(100),
    weight_kg DECIMAL(8, 3),
    dimensions VARCHAR(100),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    INDEX idx_sku (sku),
    INDEX idx_name (name),
    INDEX idx_category (category_id),
    INDEX idx_stock (stock_quantity),
    INDEX idx_active (is_active),
    INDEX idx_reorder (stock_quantity, reorder_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- TABLE: orders
-- ============================================================================
CREATE TABLE orders (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    order_number VARCHAR(30) NOT NULL UNIQUE,
    user_id BIGINT UNSIGNED NOT NULL,
    customer_name VARCHAR(200) NOT NULL,
    customer_email VARCHAR(100),
    customer_phone VARCHAR(30),
    shipping_address TEXT,
    billing_address TEXT,
    status ENUM('PENDING', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'REFUNDED') NOT NULL DEFAULT 'PENDING',
    payment_status ENUM('PENDING', 'PAID', 'PARTIAL', 'REFUNDED', 'FAILED') NOT NULL DEFAULT 'PENDING',
    subtotal DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (subtotal >= 0),
    tax_amount DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0),
    shipping_cost DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (shipping_cost >= 0),
    discount_amount DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    total_amount DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
    notes TEXT,
    ordered_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    confirmed_at TIMESTAMP NULL,
    shipped_at TIMESTAMP NULL,
    delivered_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    INDEX idx_order_number (order_number),
    INDEX idx_user (user_id),
    INDEX idx_status (status),
    INDEX idx_payment_status (payment_status),
    INDEX idx_ordered_at (ordered_at),
    INDEX idx_customer (customer_email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- TABLE: order_items
-- ============================================================================
CREATE TABLE order_items (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    order_id BIGINT UNSIGNED NOT NULL,
    product_id BIGINT UNSIGNED NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    unit_price DECIMAL(12, 2) NOT NULL CHECK (unit_price >= 0),
    discount DECIMAL(12, 2) NOT NULL DEFAULT 0 CHECK (discount >= 0),
    line_total DECIMAL(12, 2) NOT NULL CHECK (line_total >= 0),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    FOREIGN KEY (order_id) REFERENCES orders(id) ON DELETE CASCADE ON UPDATE CASCADE,
    FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    UNIQUE KEY uk_order_product (order_id, product_id),
    INDEX idx_order (order_id),
    INDEX idx_product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- TABLE: inventory_transactions (Audit Trail)
-- ============================================================================
CREATE TABLE inventory_transactions (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    product_id BIGINT UNSIGNED NOT NULL,
    transaction_type ENUM('IN', 'OUT', 'ADJUSTMENT', 'RETURN', 'DAMAGED') NOT NULL,
    quantity INT NOT NULL,
    reference_type ENUM('ORDER', 'PURCHASE', 'MANUAL', 'RETURN') NOT NULL,
    reference_id BIGINT UNSIGNED,
    user_id BIGINT UNSIGNED NOT NULL,
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    INDEX idx_product (product_id),
    INDEX idx_type (transaction_type),
    INDEX idx_reference (reference_type, reference_id),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- VIEW: low_stock_products
-- ============================================================================
CREATE OR REPLACE VIEW low_stock_products AS
SELECT
    p.id,
    p.sku,
    p.name,
    p.stock_quantity,
    p.reorder_level,
    p.max_stock_level,
    c.name AS category_name,
    (p.reorder_level - p.stock_quantity) AS shortage_quantity
FROM products p
JOIN categories c ON p.category_id = c.id
WHERE p.is_active = TRUE
  AND p.stock_quantity <= p.reorder_level
ORDER BY p.stock_quantity ASC, p.reorder_level DESC;

-- ============================================================================
-- VIEW: order_summary
-- ============================================================================
CREATE OR REPLACE VIEW order_summary AS
SELECT
    o.id,
    o.order_number,
    o.customer_name,
    o.customer_email,
    o.status,
    o.payment_status,
    o.total_amount,
    o.ordered_at,
    u.full_name AS created_by,
    COUNT(oi.id) AS item_count,
    SUM(oi.quantity) AS total_quantity
FROM orders o
JOIN users u ON o.user_id = u.id
LEFT JOIN order_items oi ON o.id = oi.order_id
GROUP BY o.id, o.order_number, o.customer_name, o.customer_email, o.status,
         o.payment_status, o.total_amount, o.ordered_at, u.full_name;

-- ============================================================================
-- STORED PROCEDURE: Create Order with Inventory Update
-- ============================================================================
DELIMITER $$
CREATE PROCEDURE create_order_with_inventory(
    IN p_user_id BIGINT UNSIGNED,
    IN p_customer_name VARCHAR(200),
    IN p_customer_email VARCHAR(100),
    IN p_customer_phone VARCHAR(30),
    IN p_shipping_address TEXT,
    IN p_billing_address TEXT,
    IN p_notes TEXT,
    IN p_items_json JSON
)
BEGIN
    DECLARE v_order_id BIGINT UNSIGNED;
    DECLARE v_order_number VARCHAR(30);
    DECLARE v_subtotal DECIMAL(12,2) DEFAULT 0;
    DECLARE v_tax DECIMAL(12,2) DEFAULT 0;
    DECLARE v_shipping DECIMAL(12,2) DEFAULT 0;
    DECLARE v_discount DECIMAL(12,2) DEFAULT 0;
    DECLARE v_total DECIMAL(12,2) DEFAULT 0;
    DECLARE v_item_count INT DEFAULT 0;
    DECLARE i INT DEFAULT 0;
    DECLARE v_product_id BIGINT UNSIGNED;
    DECLARE v_quantity INT;
    DECLARE v_unit_price DECIMAL(12,2);
    DECLARE v_item_discount DECIMAL(12,2);
    DECLARE v_line_total DECIMAL(12,2);
    DECLARE v_stock INT;

    -- Generate order number
    SET v_order_number = CONCAT('ORD-', DATE_FORMAT(NOW(), '%Y%m%d'), '-', LPAD(FLOOR(RAND() * 10000), 4, '0'));

    -- Start transaction
    START TRANSACTION;

    -- Insert order header
    INSERT INTO orders (order_number, user_id, customer_name, customer_email, customer_phone,
                        shipping_address, billing_address, status, payment_status, notes)
    VALUES (v_order_number, p_user_id, p_customer_name, p_customer_email, p_customer_phone,
            p_shipping_address, p_billing_address, 'PENDING', 'PENDING', p_notes);

    SET v_order_id = LAST_INSERT_ID();

    -- Process items from JSON
    SET v_item_count = JSON_LENGTH(p_items_json);

    WHILE i < v_item_count DO
        SET v_product_id = JSON_UNQUOTE(JSON_EXTRACT(p_items_json, CONCAT('$[', i, '].product_id')));
        SET v_quantity = JSON_UNQUOTE(JSON_EXTRACT(p_items_json, CONCAT('$[', i, '].quantity')));
        SET v_unit_price = JSON_UNQUOTE(JSON_EXTRACT(p_items_json, CONCAT('$[', i, '].unit_price')));
        SET v_item_discount = COALESCE(JSON_UNQUOTE(JSON_EXTRACT(p_items_json, CONCAT('$[', i, '].discount'))), 0);
        SET v_line_total = (v_unit_price * v_quantity) - v_item_discount;

        -- Check stock
        SELECT stock_quantity INTO v_stock FROM products WHERE id = v_product_id FOR UPDATE;

        IF v_stock < v_quantity THEN
            ROLLBACK;
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Insufficient stock for product';
        END IF;

        -- Insert order item
        INSERT INTO order_items (order_id, product_id, quantity, unit_price, discount, line_total)
        VALUES (v_order_id, v_product_id, v_quantity, v_unit_price, v_item_discount, v_line_total);

        -- Update product stock
        UPDATE products SET stock_quantity = stock_quantity - v_quantity WHERE id = v_product_id;

        -- Log inventory transaction
        INSERT INTO inventory_transactions (product_id, transaction_type, quantity, reference_type, reference_id, user_id, notes)
        VALUES (v_product_id, 'OUT', v_quantity, 'ORDER', v_order_id, p_user_id, CONCAT('Order ', v_order_number));

        SET v_subtotal = v_subtotal + (v_unit_price * v_quantity);
        SET v_discount = v_discount + v_item_discount;
        SET i = i + 1;
    END WHILE;

    -- Calculate totals (tax 10%, shipping $10 for orders < $100)
    SET v_tax = (v_subtotal - v_discount) * 0.10;
    SET v_shipping = CASE WHEN (v_subtotal - v_discount) >= 100 THEN 0 ELSE 10 END;
    SET v_total = v_subtotal + v_tax + v_shipping - v_discount;

    -- Update order with totals
    UPDATE orders SET subtotal = v_subtotal, tax_amount = v_tax, shipping_cost = v_shipping,
                      discount_amount = v_discount, total_amount = v_total
    WHERE id = v_order_id;

    COMMIT;

    SELECT v_order_id AS order_id, v_order_number AS order_number, v_total AS total_amount;
END$$
DELIMITER ;

-- ============================================================================
-- TRIGGER: Update product updated_at on stock change
-- ============================================================================
DELIMITER $$
CREATE TRIGGER trg_products_stock_update
BEFORE UPDATE ON products
FOR EACH ROW
BEGIN
    IF OLD.stock_quantity != NEW.stock_quantity THEN
        SET NEW.updated_at = CURRENT_TIMESTAMP;
    END IF;
END$$
DELIMITER ;

-- ============================================================================
-- INDEXES FOR PERFORMANCE
-- ============================================================================
-- Composite index for order search
CREATE INDEX idx_orders_user_status_date ON orders(user_id, status, ordered_at);

-- Index for inventory transactions by product and date
CREATE INDEX idx_inv_trans_product_date ON inventory_transactions(product_id, created_at);

-- ============================================================================
-- SAMPLE DATA INSERTS
-- ============================================================================

-- Insert default admin user (password: admin123 - BCrypt hashed)
INSERT INTO users (username, email, password_hash, full_name, role, is_active) VALUES
('admin', 'admin@inventory.com', '$2a$10$CTRDklhN0vuqn7btc5I21u147ncHNTsvJ13C2ih9IulnD6Oo7pfAa', 'System Administrator', 'ADMIN', TRUE),
('staff1', 'staff1@inventory.com', '$2a$10$CTRDklhN0vuqn7btc5I21u147ncHNTsvJ13C2ih9IulnD6Oo7pfAa', 'John Staff', 'STAFF', TRUE),
('staff2', 'staff2@inventory.com', '$2a$10$CTRDklhN0vuqn7btc5I21u147ncHNTsvJ13C2ih9IulnD6Oo7pfAa', 'Jane Staff', 'STAFF', TRUE);

-- Insert categories
INSERT INTO categories (name, description, is_active) VALUES
('Electronics', 'Electronic devices and accessories', TRUE),
('Clothing', 'Apparel and fashion items', TRUE),
('Home & Garden', 'Home improvement and garden supplies', TRUE),
('Sports & Outdoors', 'Sports equipment and outdoor gear', TRUE),
('Books & Media', 'Books, movies, and digital media', TRUE),
('Health & Beauty', 'Health, wellness, and beauty products', TRUE);

-- Insert sample products
INSERT INTO products (sku, name, description, category_id, unit_price, cost_price, stock_quantity, reorder_level, max_stock_level, barcode, weight_kg, dimensions, is_active) VALUES
('ELEC-001', 'Wireless Bluetooth Headphones', 'Premium noise-cancelling headphones with 30hr battery', 1, 149.99, 75.00, 25, 10, 200, '8806084027321', 0.25, '18x16x8 cm', TRUE),
('ELEC-002', 'USB-C Hub 7-in-1', 'Multi-port adapter with HDMI, USB-A, SD card reader', 1, 49.99, 22.00, 50, 15, 300, '8806084027338', 0.15, '12x4x1 cm', TRUE),
('ELEC-003', 'Mechanical Keyboard RGB', 'Hot-swappable mechanical keyboard with RGB backlight', 1, 129.99, 65.00, 15, 8, 150, '8806084027345', 1.2, '44x14x4 cm', TRUE),
('CLTH-001', 'Organic Cotton T-Shirt', '100% organic cotton, pre-shrunk, multiple colors', 2, 29.99, 12.00, 100, 20, 500, '8806084027352', 0.18, '30x25x2 cm', TRUE),
('CLTH-002', 'Denim Jeans Slim Fit', 'Premium stretch denim, slim fit, various washes', 2, 79.99, 35.00, 40, 15, 200, '8806084027369', 0.55, '35x28x3 cm', TRUE),
('HOME-001', 'Ceramic Planter Set (3pc)', 'Modern ceramic planters with drainage holes', 3, 44.99, 18.00, 30, 10, 150, '8806084027376', 2.5, '25x25x20 cm', TRUE),
('HOME-002', 'LED Desk Lamp', 'Adjustable brightness, touch control, USB charging port', 3, 39.99, 16.00, 22, 8, 100, '8806084027383', 0.8, '15x15x40 cm', TRUE),
('SPRT-001', 'Yoga Mat Premium', 'Non-slip, eco-friendly TPE material, 6mm thickness', 4, 34.99, 14.00, 60, 15, 300, '8806084027390', 1.2, '183x61x0.6 cm', TRUE),
('SPRT-002', 'Resistance Bands Set (5pc)', 'Stackable resistance bands with door anchor', 4, 24.99, 10.00, 80, 20, 400, '8806084027406', 0.5, '25x15x5 cm', TRUE),
('BOOK-001', 'Clean Code - Robert Martin', 'Software craftsmanship guide, paperback', 5, 42.99, 20.00, 35, 10, 200, '9780132350884', 0.6, '23x18x3 cm', TRUE),
('BOOK-002', 'Design Patterns - GoF', 'Classic design patterns reference book', 5, 54.99, 25.00, 20, 8, 100, '9780201633610', 0.9, '24x19x4 cm', TRUE),
('HLTH-001', 'Vitamin D3 5000 IU (120ct)', 'High potency vitamin D3 softgels', 6, 19.99, 8.00, 150, 30, 500, '8806084027413', 0.15, '10x5x5 cm', TRUE);

-- Insert sample orders
INSERT INTO orders (order_number, user_id, customer_name, customer_email, customer_phone,
                    shipping_address, billing_address, status, payment_status,
                    subtotal, tax_amount, shipping_cost, discount_amount, total_amount,
                    ordered_at, confirmed_at) VALUES
('ORD-20240115-0001', 2, 'Alice Johnson', 'alice@email.com', '555-0101',
 '123 Main St, Springfield, IL 62701', '123 Main St, Springfield, IL 62701',
 'DELIVERED', 'PAID', 299.97, 30.00, 0.00, 0.00, 329.97, '2024-01-15 10:30:00', '2024-01-15 11:00:00'),
('ORD-20240116-0002', 2, 'Bob Smith', 'bob@email.com', '555-0102',
 '456 Oak Ave, Chicago, IL 60601', '456 Oak Ave, Chicago, IL 60601',
 'SHIPPED', 'PAID', 109.98, 11.00, 10.00, 0.00, 130.98, '2024-01-16 14:20:00', '2024-01-16 15:00:00'),
('ORD-20240117-0003', 3, 'Carol Davis', 'carol@email.com', '555-0103',
 '789 Pine Rd, Denver, CO 80201', '789 Pine Rd, Denver, CO 80201',
 'PROCESSING', 'PAID', 174.97, 17.50, 0.00, 10.00, 182.47, '2024-01-17 09:15:00', '2024-01-17 09:30:00'),
('ORD-20240118-0004', 2, 'David Wilson', 'david@email.com', '555-0104',
 '321 Elm St, Austin, TX 78701', '321 Elm St, Austin, TX 78701',
 'PENDING', 'PENDING', 64.98, 6.50, 10.00, 0.00, 81.48, '2024-01-18 16:45:00', NULL),
('ORD-20240119-0005', 3, 'Emma Brown', 'emma@email.com', '555-0105',
 '654 Maple Dr, Seattle, WA 98101', '654 Maple Dr, Seattle, WA 98101',
 'CONFIRMED', 'PAID', 399.96, 40.00, 0.00, 20.00, 419.96, '2024-01-19 11:00:00', '2024-01-19 11:30:00');

-- Insert order items
INSERT INTO order_items (order_id, product_id, quantity, unit_price, discount, line_total) VALUES
(1, 1, 2, 149.99, 0.00, 299.98),
(2, 4, 2, 29.99, 0.00, 59.98),
(2, 5, 1, 49.99, 0.00, 49.99),
(3, 3, 1, 129.99, 0.00, 129.99),
(3, 7, 1, 44.99, 0.00, 44.98),
(4, 8, 1, 34.99, 0.00, 34.99),
(4, 9, 1, 29.99, 0.00, 29.99),
(5, 1, 1, 149.99, 0.00, 149.99),
(5, 2, 2, 49.99, 0.00, 99.98),
(5, 10, 2, 42.99, 10.00, 75.98),
(5, 11, 1, 54.99, 10.00, 44.99);

-- Insert inventory transactions for audit trail
INSERT INTO inventory_transactions (product_id, transaction_type, quantity, reference_type, reference_id, user_id, notes) VALUES
(1, 'OUT', 2, 'ORDER', 1, 2, 'Order ORD-20240115-0001'),
(4, 'OUT', 2, 'ORDER', 2, 2, 'Order ORD-20240116-0002'),
(5, 'OUT', 1, 'ORDER', 2, 2, 'Order ORD-20240116-0002'),
(3, 'OUT', 1, 'ORDER', 3, 3, 'Order ORD-20240117-0003'),
(7, 'OUT', 1, 'ORDER', 3, 3, 'Order ORD-20240117-0003'),
(8, 'OUT', 1, 'ORDER', 4, 2, 'Order ORD-20240118-0004'),
(9, 'OUT', 1, 'ORDER', 4, 2, 'Order ORD-20240118-0004'),
(1, 'OUT', 1, 'ORDER', 5, 3, 'Order ORD-20240119-0005'),
(2, 'OUT', 2, 'ORDER', 5, 3, 'Order ORD-20240119-0005'),
(10, 'OUT', 2, 'ORDER', 5, 3, 'Order ORD-20240119-0005'),
(11, 'OUT', 1, 'ORDER', 5, 3, 'Order ORD-20240119-0005');

-- ============================================================================
-- USEFUL ANALYTICS QUERIES
-- ============================================================================

-- 1. Dashboard: Total Revenue (All Time)
-- SELECT COALESCE(SUM(total_amount), 0) AS total_revenue FROM orders WHERE payment_status = 'PAID';

-- 2. Dashboard: Monthly Revenue Trend
-- SELECT DATE_FORMAT(ordered_at, '%Y-%m') AS month,
--        COUNT(*) AS order_count,
--        COALESCE(SUM(total_amount), 0) AS revenue
-- FROM orders
-- WHERE payment_status = 'PAID'
-- GROUP BY DATE_FORMAT(ordered_at, '%Y-%m')
-- ORDER BY month DESC LIMIT 12;

-- 3. Dashboard: Low Stock Alert List
-- SELECT * FROM low_stock_products;

-- 4. Dashboard: Top Selling Products
-- SELECT p.sku, p.name, SUM(oi.quantity) AS total_sold,
--        SUM(oi.line_total) AS total_revenue
-- FROM order_items oi
-- JOIN products p ON oi.product_id = p.id
-- JOIN orders o ON oi.order_id = o.id
-- WHERE o.payment_status = 'PAID'
-- GROUP BY p.id, p.sku, p.name
-- ORDER BY total_sold DESC LIMIT 10;

-- 5. Dashboard: Orders by Status
-- SELECT status, COUNT(*) AS count, COALESCE(SUM(total_amount), 0) AS total_value
-- FROM orders
-- GROUP BY status ORDER BY count DESC;

-- 6. Dashboard: Revenue by Category
-- SELECT c.name AS category, COALESCE(SUM(oi.line_total), 0) AS revenue,
--        COUNT(DISTINCT oi.order_id) AS order_count
-- FROM order_items oi
-- JOIN products p ON oi.product_id = p.id
-- JOIN categories c ON p.category_id = c.id
-- JOIN orders o ON oi.order_id = o.id
-- WHERE o.payment_status = 'PAID'
-- GROUP BY c.id, c.name
-- ORDER BY revenue DESC;

-- 7. Recent Orders with Details
-- SELECT o.order_number, o.customer_name, o.status, o.payment_status,
--        o.total_amount, o.ordered_at, u.full_name AS created_by
-- FROM orders o
-- JOIN users u ON o.user_id = u.id
-- ORDER BY o.ordered_at DESC LIMIT 20;

-- 8. Inventory Value Report
-- SELECT p.sku, p.name, p.stock_quantity, p.unit_price, p.cost_price,
--        (p.stock_quantity * p.unit_price) AS retail_value,
--        (p.stock_quantity * p.cost_price) AS cost_value,
--        c.name AS category
-- FROM products p
-- JOIN categories c ON p.category_id = c.id
-- WHERE p.is_active = TRUE
-- ORDER BY retail_value DESC;

-- 9. Staff Performance (Orders Processed)
-- SELECT u.full_name, COUNT(o.id) AS orders_processed,
--        COALESCE(SUM(o.total_amount), 0) AS total_sales
-- FROM users u
-- LEFT JOIN orders o ON u.id = o.user_id AND o.status IN ('CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED')
-- WHERE u.role = 'STAFF'
-- GROUP BY u.id, u.full_name
-- ORDER BY orders_processed DESC;

-- 10. Pending Orders Requiring Action
-- SELECT o.order_number, o.customer_name, o.total_amount, o.ordered_at,
--        TIMESTAMPDIFF(HOUR, o.ordered_at, NOW()) AS hours_pending
-- FROM orders o
-- WHERE o.status IN ('PENDING', 'CONFIRMED')
-- ORDER BY o.ordered_at ASC;