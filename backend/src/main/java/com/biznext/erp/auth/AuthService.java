package com.biznext.erp.auth;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {
    private static final Set<String> ALLOWED_ROLES = Set.of(
            "owner", "admin", "manager", "purchase_manager", "inventory_manager", "cashier", "staff"
    );
    private static final java.util.regex.Pattern EMAIL_PATTERN =
            java.util.regex.Pattern.compile("^[^@\\s]+@(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,}$");

    private static final String SAFE_USER_COLUMNS =
            "id, business_id, username, full_name, email, phone, role, is_active, "
                    + "profile_image_url, profile_image_public_id, created_at";

    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> register(RegisterRequest request) {
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        String fullName = request.fullName().trim();
        String email = emptyToNull(request.email());
        String phone = emptyToNull(request.phone());
        String role = normalizeRole(request.role(), "owner");

        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE LOWER(username) = ?",
                Integer.class, username);
        if (existing != null && existing > 0) {
            throw new ApiException("Username already exists.", HttpStatus.CONFLICT);
        }

        if (request.businessId() != null) {
            verifyActiveBusiness(request.businessId());
        }

        Number key = jdbc.queryForObject(
                "INSERT INTO app_users (business_id, username, password_hash, full_name, email, phone, role) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Number.class, request.businessId(), username, passwordEncoder.encode(request.password()),
                fullName, email, phone, role);
        long userId = key.longValue();

        if (request.businessId() != null) {
            jdbc.update(
                    "INSERT INTO user_businesses (user_id, business_id, role) VALUES (?, ?, ?) "
                            + "ON CONFLICT (user_id, business_id) DO UPDATE SET role = EXCLUDED.role",
                    userId, request.businessId(), role);
        }

        return Map.of(
                "id", userId,
                "username", username,
                "fullName", fullName,
                "role", role
        );
    }

    @Transactional
    public Map<String, Object> login(LoginRequest request) {
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> users = jdbc.queryForList(
                "SELECT id, business_id, password_hash, full_name, role, is_active FROM app_users WHERE LOWER(username) = ?",
                username);
        if (users.isEmpty()) {
            throw new ApiException("Invalid username or password.", HttpStatus.UNAUTHORIZED);
        }

        Map<String, Object> user = users.get(0);
        if (!Boolean.TRUE.equals(user.get("is_active"))
                || !passwordEncoder.matches(request.password(), String.valueOf(user.get("password_hash")))) {
            throw new ApiException("Invalid username or password.", HttpStatus.UNAUTHORIZED);
        }

        Long userId = ((Number) user.get("id")).longValue();
        Long businessId = request.businessId();
        if (businessId != null) {
            verifyActiveBusiness(businessId);
            if (!userHasBusinessAccess(userId, businessId, user.get("business_id"))) {
                throw new ApiException("Access denied: user does not belong to the requested business.", HttpStatus.FORBIDDEN);
            }
        }

        String token = UUID.randomUUID() + "-" + UUID.randomUUID();
        jdbc.update(
                "INSERT INTO auth_sessions (user_id, business_id, token_hash, expires_at) VALUES (?, ?, ?, ?)",
                userId, businessId, sha256(token), LocalDateTime.now().plusDays(30));

        return Map.of(
                "token", token,
                "userId", userId,
                "businessId", businessId == null ? 0 : businessId,
                "username", username,
                "fullName", String.valueOf(user.get("full_name")),
                "role", String.valueOf(user.get("role"))
        );
    }

    @Transactional
    public Map<String, Object> purgeSample(Long businessId) {
        verifyBusinessExists(businessId);
        jdbc.update("DELETE FROM loyalty_transactions WHERE business_id = ?", businessId);
        jdbc.update("DELETE FROM sale_items WHERE sale_id IN (SELECT id FROM sales WHERE business_id = ?)", businessId);
        jdbc.update("DELETE FROM sales WHERE business_id = ?", businessId);
        jdbc.update("DELETE FROM purchase_items WHERE purchase_id IN (SELECT id FROM purchases WHERE business_id = ?)", businessId);
        jdbc.update("DELETE FROM purchases WHERE business_id = ?", businessId);
        jdbc.update("DELETE FROM inventory_movements WHERE business_id = ?", businessId);
        return Map.of("businessId", businessId, "purged", true);
    }

    public Map<String, Object> usernameTaken(String username) {
        if (username == null || username.isBlank()) {
            throw new ApiException("username is required.", HttpStatus.BAD_REQUEST);
        }
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE LOWER(username) = LOWER(?)",
                Integer.class, username.trim());
        return Map.of("taken", count != null && count > 0);
    }

    public List<Map<String, Object>> listUsers(Long businessId) {
        if (businessId != null) {
            if (businessId <= 0) {
                throw new ApiException("businessId must be positive.", HttpStatus.BAD_REQUEST);
            }
            return jdbc.queryForList(
                    "SELECT u.id, u.business_id, u.username, u.full_name, u.email, u.phone, u.role, "
                            + "u.is_active, u.profile_image_url, u.profile_image_public_id, u.created_at "
                            + "FROM app_users u JOIN user_businesses ub ON ub.user_id = u.id "
                            + "WHERE ub.business_id = ? AND u.is_active = TRUE ORDER BY u.full_name",
                    businessId);
        }
        return jdbc.queryForList(
                "SELECT " + SAFE_USER_COLUMNS + " FROM app_users WHERE is_active = TRUE ORDER BY full_name");
    }

    public Map<String, Object> getUser(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT " + SAFE_USER_COLUMNS + " FROM app_users WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException("User not found.", HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> updateUser(Long id, UpdateUserRequest request) {
        getUser(id);
        String email = request.email() == null ? "" : request.email().trim();
        if (email.isEmpty() || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new ApiException("Please enter a valid email address.", HttpStatus.BAD_REQUEST);
        }
        String role = normalizeRole(request.role(), "staff");
        boolean active = request.active() == null || request.active();
        jdbc.update(
                "UPDATE app_users SET full_name = ?, email = ?, phone = ?, role = ?, is_active = ? WHERE id = ?",
                request.fullName().trim(),
                email,
                emptyToNull(request.phone()),
                role,
                active,
                id);
        return getUser(id);
    }

    @Transactional
    public Map<String, Object> changePassword(Long id, ChangePasswordRequest request) {
        getUser(id);
        jdbc.update("UPDATE app_users SET password_hash = ? WHERE id = ?",
                passwordEncoder.encode(request.password()), id);
        return Map.of("id", id, "updated", true);
    }

    private void verifyBusinessExists(Long businessId) {
        List<Map<String, Object>> businesses = jdbc.queryForList(
                "SELECT id, is_active FROM businesses WHERE id = ?", businessId);
        if (businesses.isEmpty()) {
            throw new ApiException("Business not found.", HttpStatus.NOT_FOUND);
        }
    }

    private void verifyActiveBusiness(Long businessId) {
        List<Map<String, Object>> businesses = jdbc.queryForList(
                "SELECT id, is_active FROM businesses WHERE id = ?", businessId);
        if (businesses.isEmpty()) {
            throw new ApiException("Business not found.", HttpStatus.NOT_FOUND);
        }
        if (!Boolean.TRUE.equals(businesses.get(0).get("is_active"))) {
            throw new ApiException("Business is inactive.", HttpStatus.BAD_REQUEST);
        }
    }

    private boolean userHasBusinessAccess(Long userId, Long businessId, Object userBusinessIdObj) {
        Integer membership = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_businesses WHERE user_id = ? AND business_id = ?",
                Integer.class, userId, businessId);
        if (membership != null && membership > 0) {
            return true;
        }
        Integer ownerCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM businesses WHERE id = ? AND owner_id = ?",
                Integer.class, businessId, userId);
        if (ownerCount != null && ownerCount > 0) {
            return true;
        }
        return userBusinessIdObj instanceof Number num && num.longValue() == businessId;
    }

    private static String normalizeRole(String role, String defaultRole) {
        String normalized = role == null || role.isBlank()
                ? defaultRole
                : role.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_ROLES.contains(normalized)) {
            throw new ApiException("Invalid role. Allowed roles: " + String.join(", ", ALLOWED_ROLES) + ".",
                    HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
