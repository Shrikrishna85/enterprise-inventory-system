package com.inventory.service;

import com.inventory.model.Order;
import com.inventory.model.OrderItem;
import com.inventory.model.Product;
import com.inventory.repository.OrderRepository;
import com.inventory.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private OrderService orderService;

    @Test
    void createsOrderUsingDatabasePriceAndUpdatesStockWithinOrder() {
        Product product = Product.builder()
                .id(7L)
                .name("Keyboard")
                .unitPrice(new BigDecimal("12.50"))
                .stockQuantity(10)
                .active(true)
                .build();
        OrderItem item = OrderItem.builder()
                .productId(7L)
                .quantity(2)
                .unitPrice(new BigDecimal("0.01"))
                .discount(new BigDecimal("1.00"))
                .build();
        Order order = Order.builder().userId(3L).orderItems(List.of(item)).build();

        when(productRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(product));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(42L);
            saved.setOrderNumber("ORD-42");
            return saved;
        });
        when(orderRepository.findOrderItemsByOrderId(42L)).thenReturn(List.of(item));

        Order saved = orderService.createOrder(order);

        assertEquals(new BigDecimal("25.00"), saved.getSubtotal());
        assertEquals(new BigDecimal("1.00"), saved.getDiscountAmount());
        assertEquals(new BigDecimal("2.40"), saved.getTaxAmount());
        assertEquals(new BigDecimal("10"), saved.getShippingCost());
        assertEquals(new BigDecimal("36.40"), saved.getTotalAmount());
        assertEquals(8, product.getStockQuantity());
        assertEquals(new BigDecimal("12.50"), item.getUnitPrice());
        verify(orderRepository).addOrderItem(item);
        verify(productRepository).addInventoryTransaction(7L, "OUT", 2, "ORDER", 42L, 3L, "Order ORD-42");
    }

    @Test
    void rejectsDiscountLargerThanLinePriceWithoutSavingOrder() {
        Product product = Product.builder()
                .id(7L)
                .name("Keyboard")
                .unitPrice(new BigDecimal("12.50"))
                .stockQuantity(10)
                .active(true)
                .build();
        OrderItem item = OrderItem.builder()
                .productId(7L)
                .quantity(1)
                .discount(new BigDecimal("13.00"))
                .build();

        when(productRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(product));

        assertThrows(IllegalArgumentException.class, () -> orderService.createOrder(
                Order.builder().userId(3L).orderItems(List.of(item)).build()));

        verify(orderRepository, never()).save(any(Order.class));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void cancellationRestoresInventoryAndWritesReturnAudit() {
        Order order = Order.builder()
                .id(42L)
                .orderNumber("ORD-42")
                .userId(3L)
                .status(Order.Status.PENDING)
                .build();
        OrderItem item = OrderItem.builder().productId(7L).quantity(3).build();
        Product product = Product.builder().id(7L).stockQuantity(4).build();
        when(orderRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(order));
        when(orderRepository.findOrderItemsByOrderId(42L)).thenReturn(List.of(item));
        when(productRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(product));

        orderService.updateOrderStatus(42L, Order.Status.CANCELLED);

        assertEquals(Order.Status.CANCELLED, order.getStatus());
        assertEquals(7, product.getStockQuantity());
        verify(productRepository).addInventoryTransaction(7L, "RETURN", 3, "RETURN", 42L, 3L,
                "Inventory restored for cancelled order ORD-42");
    }

    @Test
    void doesNotRestoreInventoryWhenShippedOrderCannotBeCancelled() {
        Order order = Order.builder()
                .id(42L)
                .status(Order.Status.SHIPPED)
                .build();
        when(orderRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(order));

        assertThrows(IllegalArgumentException.class,
                () -> orderService.updateOrderStatus(42L, Order.Status.CANCELLED));

        verify(productRepository, never()).findByIdForUpdate(any());
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void refundingDeliveredOrderAlsoMarksPaymentAsRefunded() {
        Order order = Order.builder()
                .id(42L)
                .status(Order.Status.DELIVERED)
                .paymentStatus(Order.PaymentStatus.PAID)
                .build();
        when(orderRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(order));

        orderService.updateOrderStatus(42L, Order.Status.REFUNDED);

        assertEquals(Order.Status.REFUNDED, order.getStatus());
        assertEquals(Order.PaymentStatus.REFUNDED, order.getPaymentStatus());
        verify(orderRepository).save(order);
    }

    @Test
    void cannotRefundAnUnpaidOrder() {
        Order order = Order.builder()
                .id(42L)
                .status(Order.Status.DELIVERED)
                .paymentStatus(Order.PaymentStatus.PENDING)
                .build();
        when(orderRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(order));

        assertThrows(IllegalArgumentException.class,
                () -> orderService.updateOrderStatus(42L, Order.Status.REFUNDED));

        verify(orderRepository, never()).save(any(Order.class));
    }
}
