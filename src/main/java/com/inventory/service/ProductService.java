package com.inventory.service;

import com.inventory.model.Product;
import com.inventory.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class ProductService {

    @Autowired
    private ProductRepository productRepository;

    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    public List<Product> getAllProductsWithInactive() {
        return productRepository.findAllWithInactive();
    }

    public Optional<Product> getProductById(Long id) {
        return productRepository.findById(id);
    }

    public Optional<Product> getProductBySku(String sku) {
        return productRepository.findBySku(sku);
    }

    public List<Product> getProductsByCategory(Long categoryId) {
        return productRepository.findByCategoryId(categoryId);
    }

    public List<Product> getLowStockProducts() {
        return productRepository.findLowStockProducts();
    }

    public Product saveProduct(Product product) {
        return productRepository.save(product);
    }

    @Transactional
    public Product saveProductWithAudit(Product product, Long userId) {
        int previousStock = 0;
        if (product.getId() != null) {
            Product existing = productRepository.findByIdForUpdate(product.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Product not found"));
            previousStock = existing.getStockQuantity();
        }

        Product saved = productRepository.save(product);
        int stockChange = saved.getStockQuantity() - previousStock;
        if (stockChange != 0) {
            productRepository.addInventoryTransaction(saved.getId(), "ADJUSTMENT", stockChange,
                    "MANUAL", saved.getId(), userId, "Stock adjusted by an administrator");
        }
        return saved;
    }

    public void deleteProduct(Long id) {
        productRepository.deleteById(id);
    }

    public List<Product> searchProducts(String searchTerm) {
        return productRepository.searchByNameOrSku(searchTerm);
    }

    // Analytics methods
    public BigDecimal getTotalInventoryValue() {
        return productRepository.getTotalInventoryValue();
    }
}