package com.biznext.erp.business;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class BusinessService {
    private final JdbcTemplate jdbc;

    public BusinessService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> list(Long userId) {
        if (userId != null) {
            if (userId <= 0) {
                throw new ApiException("userId must be positive.", HttpStatus.BAD_REQUEST);
            }
            return jdbc.queryForList(
                    "SELECT b.*, ub.role AS user_role FROM businesses b "
                            + "JOIN user_businesses ub ON ub.business_id = b.id "
                            + "WHERE ub.user_id = ? AND b.is_active = TRUE ORDER BY b.name",
                    userId);
        }
        return jdbc.queryForList("SELECT * FROM businesses WHERE is_active = TRUE ORDER BY name");
    }

    public Map<String, Object> get(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM businesses WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException("Business not found.", HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> create(BusinessRequest request) {
        validateRequest(request);
        if (request.ownerId() != null) {
            verifyOwnerExists(request.ownerId());
        }
        String name = request.name().trim();
        String type = defaultIfBlank(request.type(), "Retail Shop");
        String currency = normalizeCurrency(request.currency());
        String currencySymbol = defaultIfBlank(request.currencySymbol(), "₹");
        String phone = request.phone().trim();
        String email = request.email().trim();
        String gstNumber = BusinessValidator.normalizeGstin(request.gstNumber());

        Number id = jdbc.queryForObject(
                "INSERT INTO businesses (name, type, address, phone, email, gst_number, currency, currency_symbol, owner_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Number.class,
                name,
                type,
                emptyToNull(request.address()),
                phone,
                email,
                gstNumber,
                currency,
                currencySymbol,
                request.ownerId());

        long businessId = id.longValue();
        if (request.ownerId() != null) {
            jdbc.update(
                    "INSERT INTO user_businesses (user_id, business_id, role) VALUES (?, ?, 'owner') "
                            + "ON CONFLICT (user_id, business_id) DO NOTHING",
                    request.ownerId(), businessId);
        }

        return get(businessId);
    }

    @Transactional
    public Map<String, Object> update(Long id, BusinessRequest request) {
        validateRequest(request);
        Map<String, Object> existing = get(id);
        if (request.ownerId() != null) {
            verifyOwnerExists(request.ownerId());
            Object existingOwnerObj = existing.get("owner_id");
            if (existingOwnerObj instanceof Number existingOwnerId
                    && existingOwnerId.longValue() != request.ownerId()) {
                throw new ApiException("Access denied: business ownership does not match ownerId.", HttpStatus.FORBIDDEN);
            }
        }

        String name = request.name().trim();
        String type = defaultIfBlank(request.type(), "Retail Shop");
        String currency = normalizeCurrency(request.currency());
        String currencySymbol = defaultIfBlank(request.currencySymbol(), "₹");
        String phone = request.phone().trim();
        String email = request.email().trim();
        String gstNumber = BusinessValidator.normalizeGstin(request.gstNumber());

        jdbc.update(
                "UPDATE businesses SET name = ?, type = ?, address = ?, phone = ?, email = ?, "
                        + "gst_number = ?, currency = ?, currency_symbol = ? WHERE id = ?",
                name,
                type,
                emptyToNull(request.address()),
                phone,
                email,
                gstNumber,
                currency,
                currencySymbol,
                id);
        return get(id);
    }

    private static void validateRequest(BusinessRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new ApiException("Business name is required.", HttpStatus.BAD_REQUEST);
        }
        String phoneError = BusinessValidator.validatePhone(request.phone());
        if (phoneError != null) {
            throw new ApiException(phoneError, HttpStatus.BAD_REQUEST);
        }
        String emailError = BusinessValidator.validateEmail(request.email());
        if (emailError != null) {
            throw new ApiException(emailError, HttpStatus.BAD_REQUEST);
        }
        String gstError = BusinessValidator.validateGstin(request.gstNumber());
        if (gstError != null) {
            throw new ApiException(gstError, HttpStatus.BAD_REQUEST);
        }
    }

    @Transactional
    public Map<String, Object> delete(Long id) {
        get(id);
        jdbc.update("UPDATE businesses SET is_active = FALSE WHERE id = ?", id);
        return Map.of("id", id, "deleted", true);
    }

    private void verifyOwnerExists(Long ownerId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE id = ?", Integer.class, ownerId);
        if (count == null || count == 0) {
            throw new ApiException("Owner user not found.", HttpStatus.NOT_FOUND);
        }
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return "INR";
        }
        String normalized = currency.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("^[A-Z]{3}$")) {
            throw new ApiException("Currency must be a valid 3-letter ISO code (e.g., INR, USD).", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
