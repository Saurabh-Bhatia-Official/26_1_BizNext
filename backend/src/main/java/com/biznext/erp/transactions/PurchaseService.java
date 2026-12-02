package com.biznext.erp.transactions;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class PurchaseService {
    private static final double TOLERANCE = 0.05;
    private static final Set<String> ALLOWED_PAYMENT_STATUSES = Set.of(
            "unpaid", "partial", "partially_paid", "paid"
    );
    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "completed", "pending", "draft", "received"
    );

    private final JdbcTemplate jdbc;

    public PurchaseService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> list(Long businessId) {
        return jdbc.queryForList(
                "SELECT p.*, s.name AS supplier_name FROM purchases p "
                        + "LEFT JOIN suppliers s ON s.id = p.supplier_id "
                        + "WHERE p.business_id = ? ORDER BY p.date DESC",
                businessId);
    }

    public Map<String, Object> get(Long id, Long businessId) {
        Map<String, Object> purchase = requireOwnedPurchase(id, businessId);
        purchase.put("items", jdbc.queryForList(
                "SELECT * FROM purchase_items WHERE purchase_id = ?", id));
        return purchase;
    }

    @Transactional
    public Map<String, Object> create(PurchaseRequest request) {
        Long businessId = request.businessId();
        String invoiceNo = request.invoiceNo().trim();
        verifyActiveBusiness(businessId);

        Integer duplicate = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchases WHERE business_id = ? AND invoice_no = ?",
                Integer.class, businessId, invoiceNo);
        if (duplicate != null && duplicate > 0) {
            throw new ApiException("Duplicate purchase invoice number.", HttpStatus.CONFLICT);
        }

        Map<String, Object> supplier = requireOwnedSupplier(request.supplierId(), businessId);
        if (!Boolean.TRUE.equals(supplier.get("is_active"))) {
            throw new ApiException("Supplier is inactive.", HttpStatus.BAD_REQUEST);
        }

        if (request.accountId() != null) {
            requireOwnedActiveAccount(request.accountId(), businessId);
        }

        double subtotal = valueOrZero(request.subtotal());
        double discount = valueOrZero(request.discount());
        double taxAmount = valueOrZero(request.taxAmount());
        double grandTotal = valueOrZero(request.grandTotal());
        double paidAmount = valueOrZero(request.paidAmount());
        double balanceDue = request.balanceDue() == null
                ? Math.max(0.0, grandTotal - paidAmount)
                : request.balanceDue();

        String status = normalizeStatus(request.status(), "completed");
        String defaultPayStatus = derivePaymentStatus(paidAmount, grandTotal);
        String paymentStatus = normalizePaymentStatus(request.paymentStatus(), defaultPayStatus);

        double itemsGrossSum = 0.0;
        double itemsNetPreTaxSum = 0.0;
        double itemsTaxSum = 0.0;
        double itemsTotalSum = 0.0;

        for (PurchaseItemRequest item : request.items()) {
            Map<String, Object> product = requireOwnedProduct(item.productId(), businessId);
            if (!Boolean.TRUE.equals(product.get("is_active"))) {
                throw new ApiException("Product " + item.productId() + " is inactive.", HttpStatus.BAD_REQUEST);
            }

            double qty = item.quantity();
            double price = item.purchasePrice();
            double itemDiscount = valueOrZero(item.discount());
            double itemTax = valueOrZero(item.taxAmount());
            double itemTotal = item.total();
            double lineGross = price * qty;

            if (itemDiscount > lineGross + TOLERANCE) {
                throw new ApiException("Item discount cannot exceed line amount for product " + item.productId() + ".",
                        HttpStatus.BAD_REQUEST);
            }

            double expectedNetTotal = (lineGross - itemDiscount) + itemTax;
            if (Math.abs(itemTotal - expectedNetTotal) > TOLERANCE
                    && Math.abs(itemTotal - lineGross) > TOLERANCE) {
                throw new ApiException("Purchase item total does not match price, quantity, discount, and tax for product "
                        + item.productId() + ".", HttpStatus.BAD_REQUEST);
            }

            itemsGrossSum += lineGross;
            itemsNetPreTaxSum += (lineGross - itemDiscount);
            itemsTaxSum += itemTax;
            itemsTotalSum += itemTotal;
        }

        if (Math.abs(subtotal - itemsGrossSum) > TOLERANCE
                && Math.abs(subtotal - itemsNetPreTaxSum) > TOLERANCE) {
            throw new ApiException("Purchase subtotal does not match the sum of purchase items.", HttpStatus.BAD_REQUEST);
        }

        if (itemsTaxSum > 0 && Math.abs(taxAmount - itemsTaxSum) > TOLERANCE) {
            throw new ApiException("Purchase tax amount does not match the sum of item taxes.", HttpStatus.BAD_REQUEST);
        }

        if (discount > subtotal + taxAmount + TOLERANCE) {
            throw new ApiException("Purchase discount cannot exceed subtotal.", HttpStatus.BAD_REQUEST);
        }

        double expectedTotal = Math.max(0.0, subtotal - discount + taxAmount);
        double expectedWithNetItems = Math.max(0.0, itemsNetPreTaxSum - discount + taxAmount);
        double expectedFromItemsTotal = Math.max(0.0, itemsTotalSum - discount);
        if (Math.abs(grandTotal - expectedTotal) > TOLERANCE
                && Math.abs(grandTotal - expectedWithNetItems) > TOLERANCE
                && Math.abs(grandTotal - expectedFromItemsTotal) > TOLERANCE) {
            throw new ApiException("Purchase grand total does not match calculated subtotal, discount, and tax.",
                    HttpStatus.BAD_REQUEST);
        }

        if (paidAmount > grandTotal + TOLERANCE) {
            throw new ApiException("Paid amount cannot exceed grand total.", HttpStatus.BAD_REQUEST);
        }
        if (Math.abs((paidAmount + balanceDue) - grandTotal) > TOLERANCE) {
            throw new ApiException("Paid amount plus balance due must equal grand total.", HttpStatus.BAD_REQUEST);
        }

        Number id = jdbc.queryForObject(
                "INSERT INTO purchases (business_id, supplier_id, invoice_no, subtotal, discount, "
                        + "tax_amount, grand_total, paid_amount, balance_due, payment_status, status, document_url, document_public_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Number.class,
                businessId,
                request.supplierId(),
                invoiceNo,
                subtotal,
                discount,
                taxAmount,
                grandTotal,
                paidAmount,
                balanceDue,
                paymentStatus,
                status,
                emptyToNull(request.documentUrl()),
                emptyToNull(request.documentPublicId()));

        long purchaseId = id.longValue();
        for (PurchaseItemRequest item : request.items()) {
            double itemDiscount = valueOrZero(item.discount());
            double itemTax = valueOrZero(item.taxAmount());
            jdbc.update(
                    "INSERT INTO purchase_items (purchase_id, product_id, quantity, purchase_price, discount, tax_amount, total_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    purchaseId, item.productId(), item.quantity(),
                    item.purchasePrice(), itemDiscount,
                    itemTax, item.total());
            jdbc.update(
                    "UPDATE products SET stock_quantity = stock_quantity + ?, purchase_price = ?, version = version + 1 "
                            + "WHERE id = ? AND business_id = ?",
                    item.quantity(), item.purchasePrice(), item.productId(), businessId);
            jdbc.update(
                    "INSERT INTO inventory_movements (business_id, product_id, warehouse_id, movement_type, quantity, unit_cost, reference_type, reference_id, created_by, note) "
                            + "VALUES (?, ?, 1, 'STOCK_IN', ?, ?, 'PURCHASE', ?, 'system', ?)",
                    businessId, item.productId(), item.quantity(), item.purchasePrice(),
                    purchaseId, invoiceNo);
        }
        return jdbc.queryForMap("SELECT * FROM purchases WHERE id = ?", purchaseId);
    }

    @Transactional
    public Map<String, Object> addPayment(Long id, Long businessId, PaymentRequest request) {
        if (request.businessId() != null && !request.businessId().equals(businessId)) {
            throw new ApiException("businessId mismatch between query parameter and request body.", HttpStatus.BAD_REQUEST);
        }

        Map<String, Object> purchase = requireOwnedPurchase(id, businessId);
        String currentStatus = String.valueOf(purchase.get("status")).toLowerCase(Locale.ROOT);
        if ("cancelled".equals(currentStatus)) {
            throw new ApiException("Cannot record payment for a cancelled purchase.", HttpStatus.BAD_REQUEST);
        }

        double balanceDue = toDouble(purchase.get("balance_due"));
        if (balanceDue <= 0.001) {
            throw new ApiException("Purchase invoice is already fully paid.", HttpStatus.BAD_REQUEST);
        }

        double amount = request.amount();
        if (amount > balanceDue + TOLERANCE) {
            throw new ApiException("Payment amount cannot exceed remaining balance due.", HttpStatus.BAD_REQUEST);
        }

        if (request.accountId() != null) {
            requireOwnedActiveAccount(request.accountId(), businessId);
        }

        double appliedAmount = Math.min(amount, balanceDue);
        double newBalance = Math.max(0.0, balanceDue - appliedAmount);
        String newPaymentStatus = newBalance <= 0.001 ? "paid" : "partially_paid";

        jdbc.update(
                "UPDATE purchases SET paid_amount = paid_amount + ?, "
                        + "balance_due = GREATEST(0, balance_due - ?), payment_status = ? WHERE id = ? AND business_id = ?",
                appliedAmount, appliedAmount, newPaymentStatus, id, businessId);
        return jdbc.queryForMap("SELECT * FROM purchases WHERE id = ? AND business_id = ?", id, businessId);
    }

    public Map<String, Object> lastPrice(Long supplierId, Long productId, Long businessId) {
        try {
            Double price = jdbc.queryForObject(
                    "SELECT pi.purchase_price FROM purchases p "
                            + "JOIN purchase_items pi ON pi.purchase_id = p.id "
                            + "WHERE p.business_id = ? AND p.supplier_id = ? AND pi.product_id = ? "
                            + "ORDER BY p.date DESC LIMIT 1",
                    Double.class, businessId, supplierId, productId);
            return Map.of("price", price == null ? 0.0 : price);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            return Map.of("price", 0.0);
        }
    }

    private void verifyActiveBusiness(Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, is_active FROM businesses WHERE id = ?", businessId);
        if (rows.isEmpty()) {
            throw new ApiException("Business not found.", HttpStatus.NOT_FOUND);
        }
        if (!Boolean.TRUE.equals(rows.get(0).get("is_active"))) {
            throw new ApiException("Business is inactive.", HttpStatus.BAD_REQUEST);
        }
    }

    private Map<String, Object> requireOwnedPurchase(Long id, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM purchases WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException("Purchase not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> purchase = rows.get(0);
        if (!businessId.equals(((Number) purchase.get("business_id")).longValue())) {
            throw new ApiException("Access denied: purchase does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        return purchase;
    }

    private Map<String, Object> requireOwnedSupplier(Long supplierId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id, is_active FROM suppliers WHERE id = ?", supplierId);
        if (rows.isEmpty()) {
            throw new ApiException("Supplier not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> supplier = rows.get(0);
        if (!businessId.equals(((Number) supplier.get("business_id")).longValue())) {
            throw new ApiException("Access denied: supplier does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        return supplier;
    }

    private Map<String, Object> requireOwnedProduct(Long productId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id, is_active FROM products WHERE id = ?", productId);
        if (rows.isEmpty()) {
            throw new ApiException("Product " + productId + " not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> product = rows.get(0);
        if (!businessId.equals(((Number) product.get("business_id")).longValue())) {
            throw new ApiException("Access denied: product " + productId + " does not belong to this business.",
                    HttpStatus.FORBIDDEN);
        }
        return product;
    }

    private void requireOwnedActiveAccount(Long accountId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id, is_active FROM chart_of_accounts WHERE id = ?", accountId);
        if (rows.isEmpty()) {
            throw new ApiException("Account not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> account = rows.get(0);
        if (!businessId.equals(((Number) account.get("business_id")).longValue())) {
            throw new ApiException("Access denied: account does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        if (!Boolean.TRUE.equals(account.get("is_active"))) {
            throw new ApiException("Payment account is inactive.", HttpStatus.BAD_REQUEST);
        }
    }

    private static String normalizePaymentStatus(String rawStatus, String fallback) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return fallback;
        }
        String normalized = rawStatus.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_PAYMENT_STATUSES.contains(normalized)) {
            throw new ApiException("Invalid paymentStatus. Allowed values: unpaid, partial, partially_paid, paid.",
                    HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private static String normalizeStatus(String rawStatus, String fallback) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return fallback;
        }
        String normalized = rawStatus.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_STATUSES.contains(normalized)) {
            throw new ApiException("Invalid purchase status. Allowed values: completed, pending, draft, received.",
                    HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private static String derivePaymentStatus(double paidAmount, double grandTotal) {
        if (paidAmount <= 0.001) {
            return "unpaid";
        }
        if (paidAmount + TOLERANCE >= grandTotal) {
            return "paid";
        }
        return "partially_paid";
    }

    private static double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }

    private static double toDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0.0;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
