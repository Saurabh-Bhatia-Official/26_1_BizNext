package com.biznext.erp.loyalty;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class LoyaltyService {
    private final JdbcTemplate jdbc;

    public LoyaltyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> adjust(LoyaltyAdjustRequest request) {
        double adjustment = request.adjustment();
        if (Math.abs(adjustment) < 0.0001) {
            throw new ApiException("Loyalty adjustment must not be zero.", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> customer = requireOwnedCustomer(request.customerId(), request.businessId());
        double current = customer.get("loyalty_points") instanceof Number num ? num.doubleValue() : 0.0;
        double updated = current + adjustment;
        if (updated < -0.0001) {
            throw new ApiException("Insufficient loyalty points for deduction.", HttpStatus.BAD_REQUEST);
        }
        updated = Math.max(0.0, updated);

        String reason = request.reason() == null ? "" : request.reason().trim();
        String createdBy = request.createdBy() == null || request.createdBy().isBlank()
                ? "system" : request.createdBy().trim();

        jdbc.update("UPDATE customers SET loyalty_points = ? WHERE id = ? AND business_id = ?",
                updated, request.customerId(), request.businessId());
        jdbc.update("INSERT INTO loyalty_transactions (business_id, customer_id, adjustment, reason, created_by) VALUES (?, ?, ?, ?, ?)",
                request.businessId(), request.customerId(), adjustment, reason, createdBy);

        return Map.of("customerId", request.customerId(), "loyaltyPoints", updated);
    }

    @Transactional
    public Map<String, Object> reset(LoyaltyResetRequest request) {
        requireOwnedCustomer(request.customerId(), request.businessId());

        String reason = request.reason() == null || request.reason().isBlank()
                ? "Points reset" : request.reason().trim();
        String createdBy = request.createdBy() == null || request.createdBy().isBlank()
                ? "system" : request.createdBy().trim();

        jdbc.update("UPDATE customers SET loyalty_points = 0 WHERE id = ? AND business_id = ?",
                request.customerId(), request.businessId());
        jdbc.update("INSERT INTO loyalty_transactions (business_id, customer_id, adjustment, reason, created_by) VALUES (?, ?, ?, ?, ?)",
                request.businessId(), request.customerId(), 0.0, reason, createdBy);

        return Map.of("customerId", request.customerId(), "loyaltyPoints", 0.0);
    }

    private Map<String, Object> requireOwnedCustomer(Long customerId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id, loyalty_points FROM customers WHERE id = ?", customerId);
        if (rows.isEmpty()) {
            throw new ApiException("Customer not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> customer = rows.get(0);
        if (!businessId.equals(((Number) customer.get("business_id")).longValue())) {
            throw new ApiException("Access denied: customer does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        return customer;
    }
}
