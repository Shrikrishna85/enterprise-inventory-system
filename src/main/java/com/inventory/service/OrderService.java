package com.inventory.service;

import com.inventory.model.Order;
import com.inventory.model.OrderItem;
import com.inventory.model.Product;
import com.inventory.repository.OrderRepository;
import com.inventory.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

@Service
public class OrderService {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    public List<Order> getAllOrders() {
        return includeItems(orderRepository.findAll());
    }

    public List<Order> getOrdersByUserId(Long userId) {
        return includeItems(orderRepository.findByUserId(userId));
    }

    public List<Order> getOrdersByStatus(Order.Status status) {
        return includeItems(orderRepository.findByStatus(status));
    }

    public Optional<Order> getOrderById(Long id) {
        return orderRepository.findById(id).map(order -> {
            order.setOrderItems(orderRepository.findOrderItemsByOrderId(id));
            return order;
        });
    }

    public Optional<Order> getOrderByNumber(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber).map(order -> {
            order.setOrderItems(orderRepository.findOrderItemsByOrderId(order.getId()));
            return order;
        });
    }

    @Transactional
    public Order createOrder(Order order) {
        if (order.getOrderItems() == null || order.getOrderItems().isEmpty()) {
            throw new IllegalArgumentException("At least one order item is required");
        }

        Set<Long> productIds = new HashSet<>();
        Map<Long, Product> lockedProducts = new HashMap<>();
        List<OrderItem> lockOrder = order.getOrderItems().stream()
                .sorted(Comparator.comparing(OrderItem::getProductId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        for (OrderItem item : lockOrder) {
            if (item.getProductId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new IllegalArgumentException("Each item must have a product and a positive quantity");
            }
            if (!productIds.add(item.getProductId())) {
                throw new IllegalArgumentException("A product can only appear once in an order");
            }

            Product product = productRepository.findByIdForUpdate(item.getProductId())
                    .filter(Product::getActive)
                    .orElseThrow(() -> new IllegalArgumentException("Product not found or inactive"));
            lockedProducts.put(product.getId(), product);
            if (product.getStockQuantity() < item.getQuantity()) {
                throw new IllegalArgumentException("Insufficient stock for product: " + product.getName());
            }

            item.setProductName(product.getName());
            item.setUnitPrice(product.getUnitPrice());
            item.setDiscount(item.getDiscount() == null ? BigDecimal.ZERO : item.getDiscount());
            BigDecimal lineGross = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            if (item.getDiscount().signum() < 0 || item.getDiscount().compareTo(lineGross) > 0) {
                throw new IllegalArgumentException("Item discount must be between zero and its line price");
            }
            item.setLineTotal(lineGross.subtract(item.getDiscount()).setScale(2, RoundingMode.HALF_UP));
        }

        calculateOrderTotals(order);
        order.setStatus(Order.Status.PENDING);
        order.setPaymentStatus(Order.PaymentStatus.PENDING);
        Order savedOrder = orderRepository.save(order);

        for (OrderItem item : order.getOrderItems()) {
            Product product = lockedProducts.get(item.getProductId());
            item.setOrderId(savedOrder.getId());
            product.setStockQuantity(product.getStockQuantity() - item.getQuantity());
            productRepository.save(product);
            orderRepository.addOrderItem(item);
            productRepository.addInventoryTransaction(product.getId(), "OUT", item.getQuantity(),
                    "ORDER", savedOrder.getId(), savedOrder.getUserId(),
                    "Order " + savedOrder.getOrderNumber());
        }

        savedOrder.setOrderItems(orderRepository.findOrderItemsByOrderId(savedOrder.getId()));
        return savedOrder;
    }

    public Order updateOrder(Order order) {
        Order existing = orderRepository.findById(order.getId())
                .orElseThrow(() -> new IllegalArgumentException("Order not found"));
        existing.setCustomerName(order.getCustomerName());
        existing.setCustomerEmail(order.getCustomerEmail());
        existing.setCustomerPhone(order.getCustomerPhone());
        existing.setShippingAddress(order.getShippingAddress());
        existing.setBillingAddress(order.getBillingAddress());
        existing.setNotes(order.getNotes());
        Order saved = orderRepository.save(existing);
        saved.setOrderItems(orderRepository.findOrderItemsByOrderId(saved.getId()));
        return saved;
    }

    @Transactional
    public void updateOrderStatus(Long orderId, Order.Status newStatus) {
        Optional<Order> orderOpt = orderRepository.findByIdForUpdate(orderId);
        Order order = orderOpt.orElseThrow(() -> new IllegalArgumentException("Order not found"));
        boolean validTransition = switch (order.getStatus()) {
            case PENDING -> newStatus == Order.Status.CONFIRMED || newStatus == Order.Status.CANCELLED;
            case CONFIRMED -> newStatus == Order.Status.PROCESSING || newStatus == Order.Status.CANCELLED;
            case PROCESSING -> newStatus == Order.Status.SHIPPED || newStatus == Order.Status.CANCELLED;
            case SHIPPED -> newStatus == Order.Status.DELIVERED;
            case DELIVERED -> newStatus == Order.Status.REFUNDED;
            case CANCELLED, REFUNDED -> false;
        };
        if (!validTransition) {
            throw new IllegalArgumentException(
                    "Order cannot move from " + order.getStatus() + " to " + newStatus);
        }
        if (newStatus == Order.Status.REFUNDED
                && order.getPaymentStatus() != Order.PaymentStatus.PAID
                && order.getPaymentStatus() != Order.PaymentStatus.PARTIAL) {
            throw new IllegalArgumentException("Only a paid order can be refunded");
        }
        if (newStatus == Order.Status.CANCELLED && order.getStatus() != Order.Status.CANCELLED) {
            restoreInventory(order);
        }

        LocalDateTime now = LocalDateTime.now();
        switch (newStatus) {
            case CONFIRMED -> order.setConfirmedAt(now);
            case SHIPPED -> order.setShippedAt(now);
            case DELIVERED -> order.setDeliveredAt(now);
            case REFUNDED -> order.setPaymentStatus(Order.PaymentStatus.REFUNDED);
        }
        order.setStatus(newStatus);
        orderRepository.save(order);
    }

    @Transactional
    public void updatePaymentStatus(Long orderId, Order.PaymentStatus paymentStatus) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found"));
        if (paymentStatus == Order.PaymentStatus.REFUNDED) {
            if (order.getPaymentStatus() != Order.PaymentStatus.PAID
                    && order.getPaymentStatus() != Order.PaymentStatus.PARTIAL) {
                throw new IllegalArgumentException("Only a paid order can be refunded");
            }
            if (order.getStatus() != Order.Status.DELIVERED
                    && order.getStatus() != Order.Status.CANCELLED) {
                throw new IllegalArgumentException("Only delivered or cancelled orders can be refunded");
            }
            if (order.getStatus() == Order.Status.DELIVERED) {
                order.setStatus(Order.Status.REFUNDED);
            }
        } else if (order.getPaymentStatus() == Order.PaymentStatus.REFUNDED) {
            throw new IllegalArgumentException("A refunded payment cannot be changed");
        }
        order.setPaymentStatus(paymentStatus);
        orderRepository.save(order);
    }

    private void calculateOrderTotals(Order order) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        
        if (order.getOrderItems() != null) {
            for (OrderItem item : order.getOrderItems()) {
                BigDecimal lineGross = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
                subtotal = subtotal.add(lineGross);
                discount = discount.add(item.getDiscount());
            }
        }
        
        BigDecimal taxableSubtotal = subtotal.subtract(discount);
        BigDecimal taxAmount = taxableSubtotal.multiply(BigDecimal.valueOf(0.10))
                .setScale(2, RoundingMode.HALF_UP);
        
        BigDecimal shippingCost = taxableSubtotal.compareTo(BigDecimal.valueOf(100)) >= 0 
                ? BigDecimal.ZERO 
                : BigDecimal.valueOf(10);
        
        BigDecimal totalAmount = taxableSubtotal.add(taxAmount).add(shippingCost)
                .setScale(2, RoundingMode.HALF_UP);
        
        order.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        order.setTaxAmount(taxAmount);
        order.setShippingCost(shippingCost);
        order.setDiscountAmount(discount.setScale(2, RoundingMode.HALF_UP));
        order.setTotalAmount(totalAmount);
    }

    private void restoreInventory(Order order) {
        List<OrderItem> items = orderRepository.findOrderItemsByOrderId(order.getId()).stream()
                .sorted(Comparator.comparing(OrderItem::getProductId))
                .toList();
        for (OrderItem item : items) {
            Optional<Product> productOpt = productRepository.findByIdForUpdate(item.getProductId());
            if (productOpt.isPresent()) {
                Product product = productOpt.get();
                product.setStockQuantity(product.getStockQuantity() + item.getQuantity());
                productRepository.save(product);
                productRepository.addInventoryTransaction(product.getId(), "RETURN", item.getQuantity(),
                        "RETURN", order.getId(), order.getUserId(),
                        "Inventory restored for cancelled order " + order.getOrderNumber());
            }
        }
    }

    // Analytics methods
    public BigDecimal getTotalRevenue() {
        return orderRepository.getTotalRevenue();
    }

    public List<Order> getRecentOrders(int limit) {
        return includeItems(orderRepository.getRecentOrders(limit));
    }

    public List<Object[]> getMonthlyRevenue() {
        return orderRepository.getMonthlyRevenue();
    }

    public List<Object[]> getOrdersByStatus() {
        return orderRepository.getOrdersByStatus();
    }

    public List<Object[]> getTopSellingProducts() {
        return orderRepository.getTopSellingProducts();
    }

    public List<Object[]> getRevenueByCategory() {
        return orderRepository.getRevenueByCategory();
    }

    public List<Object[]> getStaffPerformance() {
        return orderRepository.getStaffPerformance();
    }

    private List<Order> includeItems(List<Order> orders) {
        orders.forEach(order -> order.setOrderItems(orderRepository.findOrderItemsByOrderId(order.getId())));
        return orders;
    }
}