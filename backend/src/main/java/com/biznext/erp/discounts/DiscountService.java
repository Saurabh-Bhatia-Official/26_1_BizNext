package com.biznext.erp.discounts;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class DiscountService {
    private final JdbcTemplate jdbc;

    public DiscountService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> getCustomer(Long businessId, Long customerId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM customer_discounts WHERE business_id = ? AND customer_id = ?",
                businessId, customerId);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    @Transactional
    public Map<String, Object> upsertCustomer(CustomerDiscountRequest request) {
        requireOwnedCustomer(request.customerId(), request.businessId());
        double percentage = request.discountPercentage() == null ? 0.0 : request.discountPercentage();
        double amount = request.discountAmount() == null ? 0.0 : request.discountAmount();
        boolean active = request.active() == null || request.active();

        if (percentage > 0 && amount > 0) {
            throw new ApiException("Specify either discountPercentage or discountAmount, not both.", HttpStatus.BAD_REQUEST);
        }

        jdbc.update(
                "INSERT INTO customer_discounts (business_id, customer_id, discount_percentage, discount_amount, is_active) "
                        + "VALUES (?, ?, ?, ?, ?) "
                        + "ON CONFLICT (business_id, customer_id) DO UPDATE SET "
                        + "discount_percentage = EXCLUDED.discount_percentage, "
                        + "discount_amount = EXCLUDED.discount_amount, is_active = EXCLUDED.is_active",
                request.businessId(), request.customerId(), percentage, amount, active);

        return jdbc.queryForMap(
                "SELECT * FROM customer_discounts WHERE business_id = ? AND customer_id = ?",
                request.businessId(), request.customerId());
    }

    @Transactional
    public void deleteCustomer(Long id, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id FROM customer_discounts WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException("Customer discount not found.", HttpStatus.NOT_FOUND);
        }
        if (businessId != null && !businessId.equals(((Number) rows.get(0).get("business_id")).longValue())) {
            throw new ApiException("Access denied: customer discount does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        jdbc.update("DELETE FROM customer_discounts WHERE id = ?", id);
    }

    public Map<String, Object> getProduct(Long businessId, Long productId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM product_discounts WHERE business_id = ? AND product_id = ?",
                businessId, productId);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    @Transactional
    public Map<String, Object> upsertProduct(ProductDiscountRequest request) {
        requireOwnedProduct(request.productId(), request.businessId());
        double percentage = request.discountPercentage() == null ? 0.0 : request.discountPercentage();
        double amount = request.discountAmount() == null ? 0.0 : request.discountAmount();
        boolean active = request.active() == null || request.active();

        if (percentage > 0 && amount > 0) {
            throw new ApiException("Specify either discountPercentage or discountAmount, not both.", HttpStatus.BAD_REQUEST);
        }

        jdbc.update(
                "INSERT INTO product_discounts (business_id, product_id, discount_percentage, discount_amount, is_active) "
                        + "VALUES (?, ?, ?, ?, ?) "
                        + "ON CONFLICT (business_id, product_id) DO UPDATE SET "
                        + "discount_percentage = EXCLUDED.discount_percentage, "
                        + "discount_amount = EXCLUDED.discount_amount, is_active = EXCLUDED.is_active",
                request.businessId(), request.productId(), percentage, amount, active);

        return jdbc.queryForMap(
                "SELECT * FROM product_discounts WHERE business_id = ? AND product_id = ?",
                request.businessId(), request.productId());
    }

    @Transactional
    public void deleteProduct(Long id, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id FROM product_discounts WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException("Product discount not found.", HttpStatus.NOT_FOUND);
        }
        if (businessId != null && !businessId.equals(((Number) rows.get(0).get("business_id")).longValue())) {
            throw new ApiException("Access denied: product discount does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        jdbc.update("DELETE FROM product_discounts WHERE id = ?", id);
    }

    private void requireOwnedCustomer(Long customerId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id FROM customers WHERE id = ?", customerId);
        if (rows.isEmpty()) {
            throw new ApiException("Customer not found.", HttpStatus.NOT_FOUND);
        }
        if (!businessId.equals(((Number) rows.get(0).get("business_id")).longValue())) {
            throw new ApiException("Access denied: customer does not belong to this business.", HttpStatus.FORBIDDEN);
        }
    }

    private void requireOwnedProduct(Long productId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id FROM products WHERE id = ?", productId);
        if (rows.isEmpty()) {
            throw new ApiException("Product not found.", HttpStatus.NOT_FOUND);
        }
        if (!businessId.equals(((Number) rows.get(0).get("business_id")).longValue())) {
            throw new ApiException("Access denied: product does not belong to this business.", HttpStatus.FORBIDDEN);
        }
    }
}
