package com.biznext.erp.transactions;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class SalesService {
    private static final double TOLERANCE = 0.05;
    private static final Set<String> ALLOWED_PAYMENT_MODES = Set.of(
            "cash", "card", "upi", "credit", "bank transfer", "cheque", "split"
    );
    private static final Set<String> ALLOWED_CREATE_STATUSES = Set.of(
            "completed", "pending", "partial", "hold", "draft", "payment completed"
    );

    private final JdbcTemplate jdbc;

    public SalesService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> list(Long businessId) {
        return jdbc.queryForList(
                "SELECT * FROM sales WHERE business_id = ? ORDER BY date DESC",
                businessId);
    }

    public Map<String, Object> get(Long id, Long businessId) {
        Map<String, Object> sale = requireOwnedSale(id, businessId);
        sale.put("items", jdbc.queryForList(
                "SELECT * FROM sale_items WHERE sale_id = ?", id));
        return sale;
    }

    public Map<String, Object> nextInvoice(Long businessId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sales WHERE business_id = ?", Integer.class, businessId);
        return Map.of("invoiceNo", "INV-" + String.format("%06d", (count == null ? 0 : count) + 1));
    }

    @Transactional
    public Map<String, Object> create(SaleRequest request) {
        Long businessId = request.businessId();
        String invoiceNo = request.invoiceNo().trim();
        verifyActiveBusiness(businessId);

        Integer duplicate = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sales WHERE business_id = ? AND invoice_no = ?",
                Integer.class, businessId, invoiceNo);
        if (duplicate != null && duplicate > 0) {
            throw new ApiException("Duplicate invoice number.", HttpStatus.CONFLICT);
        }

        String paymentMode = normalizePaymentMode(request.paymentMode(), "Cash");
        String status = normalizeCreateStatus(request.status(), "completed");

        double subtotal = valueOrZero(request.subtotal());
        double discount = valueOrZero(request.discount());
        double gstAmount = valueOrZero(request.gstAmount());
        double grandTotal = valueOrZero(request.grandTotal());
        double paidAmount = valueOrZero(request.paidAmount());
        double balanceDue = request.balanceDue() == null
                ? Math.max(0.0, grandTotal - paidAmount)
                : request.balanceDue();
        double pointsEarned = valueOrZero(request.pointsEarned());
        double pointsRedeemed = valueOrZero(request.pointsRedeemed());
        double loyaltyDiscount = valueOrZero(request.loyaltyDiscount());

        if (request.customerId() != null) {
            Map<String, Object> customer = requireOwnedCustomer(request.customerId(), businessId);
            if (pointsRedeemed > 0) {
                double availablePoints = toDouble(customer.get("loyalty_points"));
                if (pointsRedeemed > availablePoints + TOLERANCE) {
                    throw new ApiException("Insufficient customer loyalty points.", HttpStatus.BAD_REQUEST);
                }
            }
        } else {
            if ("credit".equalsIgnoreCase(paymentMode) || balanceDue > TOLERANCE) {
                throw new ApiException("A valid customer is required for credit sales or unpaid balances.", HttpStatus.BAD_REQUEST);
            }
            if (pointsRedeemed > 0) {
                throw new ApiException("A valid customer is required to redeem loyalty points.", HttpStatus.BAD_REQUEST);
            }
        }

        if (request.accountId() != null) {
            requireOwnedActiveAccount(request.accountId(), businessId);
        }

        // Validate items, ownership, stock (aggregated per product), and line totals
        double itemsGrossSum = 0.0;
        double itemsNetPreTaxSum = 0.0;
        double itemsTaxSum = 0.0;
        double itemsTotalSum = 0.0;
        double itemsDiscountSum = 0.0;
        Map<Long, Double> requestedQtyByProduct = new LinkedHashMap<>();

        for (SaleItemRequest item : request.items()) {
            double qty = item.quantity();
            double price = item.price();
            double itemDiscount = valueOrZero(item.discount());
            double itemTax = valueOrZero(item.gstAmount());
            double itemTotal = item.total();
            double lineGross = price * qty;

            if (itemDiscount > lineGross + TOLERANCE) {
                throw new ApiException("Item discount cannot exceed line amount for product " + item.productId() + ".",
                        HttpStatus.BAD_REQUEST);
            }

            double expectedExclusive = (lineGross - itemDiscount) + itemTax;
            double expectedInclusive = lineGross - itemDiscount;
            if (Math.abs(itemTotal - expectedExclusive) > TOLERANCE
                    && Math.abs(itemTotal - expectedInclusive) > TOLERANCE) {
                throw new ApiException("Sale item total does not match price, quantity, discount, and tax for product "
                        + item.productId() + ".", HttpStatus.BAD_REQUEST);
            }

            requestedQtyByProduct.merge(item.productId(), qty, Double::sum);
            itemsGrossSum += lineGross;
            itemsNetPreTaxSum += (lineGross - itemDiscount);
            itemsTaxSum += itemTax;
            itemsTotalSum += itemTotal;
            itemsDiscountSum += itemDiscount;
        }

        for (Map.Entry<Long, Double> entry : requestedQtyByProduct.entrySet()) {
            Map<String, Object> product = requireOwnedProduct(entry.getKey(), businessId);
            if (!Boolean.TRUE.equals(product.get("is_active"))) {
                throw new ApiException("Product " + entry.getKey() + " is inactive.", HttpStatus.BAD_REQUEST);
            }
            double stock = toDouble(product.get("stock_quantity"));
            if (stock < entry.getValue()) {
                throw new ApiException("Insufficient stock for product " + entry.getKey(), HttpStatus.BAD_REQUEST);
            }
        }

        // Validate invoice-level subtotal, discount, tax, grandTotal, and payment breakdown
        if (Math.abs(subtotal - itemsGrossSum) > TOLERANCE
                && Math.abs(subtotal - itemsNetPreTaxSum) > TOLERANCE) {
            throw new ApiException("Invoice subtotal does not match the sum of sale items.", HttpStatus.BAD_REQUEST);
        }

        if (itemsTaxSum > 0 && Math.abs(gstAmount - itemsTaxSum) > TOLERANCE) {
            throw new ApiException("Invoice GST amount does not match the sum of item taxes.", HttpStatus.BAD_REQUEST);
        }

        if (discount + loyaltyDiscount > subtotal + gstAmount + TOLERANCE) {
            throw new ApiException("Total discounts cannot exceed the invoice amount.", HttpStatus.BAD_REQUEST);
        }

        double expectedExclusiveTotal = Math.max(0.0, subtotal + gstAmount - discount - loyaltyDiscount);
        double expectedExclusiveWithNetSubtotal = Math.max(0.0, itemsNetPreTaxSum + gstAmount - discount - loyaltyDiscount);
        double expectedInclusiveTotal = Math.max(0.0, subtotal - discount - loyaltyDiscount);
        boolean matchesExclusive = Math.abs(grandTotal - expectedExclusiveTotal) <= TOLERANCE
                || Math.abs(grandTotal - expectedExclusiveWithNetSubtotal) <= TOLERANCE;
        boolean matchesInclusive = Math.abs(itemsTotalSum - itemsNetPreTaxSum) <= TOLERANCE
                && Math.abs(grandTotal - expectedInclusiveTotal) <= TOLERANCE;
        // Also support header discount being bill-level discount while itemsTotalSum includes item discounts/tax
        double billLevelTotal = Math.max(0.0, itemsTotalSum - discount - loyaltyDiscount);
        boolean matchesBillLevel = Math.abs(grandTotal - billLevelTotal) <= TOLERANCE;

        if (!matchesExclusive && !matchesInclusive && !matchesBillLevel) {
            throw new ApiException("Invoice grand total does not match calculated subtotal, discounts, and tax.",
                    HttpStatus.BAD_REQUEST);
        }

        if (paidAmount > grandTotal + TOLERANCE) {
            throw new ApiException("Paid amount cannot exceed grand total.", HttpStatus.BAD_REQUEST);
        }
        if (Math.abs((paidAmount + balanceDue) - grandTotal) > TOLERANCE) {
            throw new ApiException("Paid amount plus balance due must equal grand total.", HttpStatus.BAD_REQUEST);
        }

        Number id = jdbc.queryForObject(
                "INSERT INTO sales (business_id, invoice_no, customer_id, subtotal, discount, "
                        + "gst_amount, grand_total, paid_amount, balance_due, payment_mode, account_id, notes, status, "
                        + "points_earned, points_redeemed, loyalty_discount) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Number.class,
                businessId,
                invoiceNo,
                request.customerId(),
                subtotal,
                discount,
                gstAmount,
                grandTotal,
                paidAmount,
                balanceDue,
                paymentMode,
                request.accountId(),
                emptyToNull(request.notes()),
                status,
                pointsEarned,
                pointsRedeemed,
                loyaltyDiscount);

        long saleId = id.longValue();
        for (SaleItemRequest item : request.items()) {
            double purchasePrice = valueOrZero(item.purchasePrice());
            double itemDiscount = valueOrZero(item.discount());
            double itemTax = valueOrZero(item.gstAmount());
            jdbc.update(
                    "INSERT INTO sale_items (sale_id, product_id, quantity, unit_price, purchase_price, discount, tax_amount, total_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    saleId, item.productId(), item.quantity(),
                    item.price(), purchasePrice,
                    itemDiscount, itemTax,
                    item.total());
            jdbc.update(
                    "UPDATE products SET stock_quantity = stock_quantity - ?, version = version + 1 "
                            + "WHERE id = ? AND business_id = ?",
                    item.quantity(), item.productId(), businessId);
            jdbc.update(
                    "INSERT INTO inventory_movements (business_id, product_id, warehouse_id, movement_type, quantity, unit_cost, reference_type, reference_id, created_by, note) "
                            + "VALUES (?, ?, 1, 'STOCK_OUT', ?, ?, 'SALE', ?, 'system', ?)",
                    businessId, item.productId(), item.quantity(), purchasePrice,
                    saleId, invoiceNo);
        }

        return jdbc.queryForMap("SELECT * FROM sales WHERE id = ?", saleId);
    }

    @Transactional
    public Map<String, Object> addPayment(Long id, Long queryBusinessId, PaymentRequest request) {
        Long businessId = resolveBusinessId(queryBusinessId, request.businessId());
        Map<String, Object> sale = requireOwnedSale(id, businessId);

        String currentStatus = String.valueOf(sale.get("status")).toLowerCase(Locale.ROOT);
        if ("voided".equals(currentStatus) || "cancelled".equals(currentStatus)) {
            throw new ApiException("Cannot record payment for a voided or cancelled sale.", HttpStatus.BAD_REQUEST);
        }

        double balanceDue = toDouble(sale.get("balance_due"));
        if (balanceDue <= 0.001) {
            throw new ApiException("Sale invoice is already fully paid.", HttpStatus.BAD_REQUEST);
        }

        double amount = request.amount();
        if (amount > balanceDue + TOLERANCE) {
            throw new ApiException("Payment amount cannot exceed remaining balance due.", HttpStatus.BAD_REQUEST);
        }

        if (request.paymentMode() != null && !request.paymentMode().isBlank()) {
            normalizePaymentMode(request.paymentMode(), "Cash");
        }
        if (request.accountId() != null) {
            requireOwnedActiveAccount(request.accountId(), businessId);
        }

        double appliedAmount = Math.min(amount, balanceDue);
        double remainingBalance = Math.max(0.0, balanceDue - appliedAmount);
        String newStatus = remainingBalance <= 0.001 && ("pending".equals(currentStatus) || "partial".equals(currentStatus))
                ? "completed"
                : String.valueOf(sale.get("status"));

        jdbc.update(
                "UPDATE sales SET paid_amount = paid_amount + ?, balance_due = GREATEST(0, balance_due - ?), status = ? "
                        + "WHERE id = ? AND business_id = ?",
                appliedAmount, appliedAmount, newStatus, id, businessId);
        return jdbc.queryForMap("SELECT * FROM sales WHERE id = ? AND business_id = ?", id, businessId);
    }

    @Transactional
    public Map<String, Object> voidSale(Long id, Long businessId) {
        Map<String, Object> sale = requireOwnedSale(id, businessId);
        String currentStatus = String.valueOf(sale.get("status")).toLowerCase(Locale.ROOT);
        if ("voided".equals(currentStatus) || "cancelled".equals(currentStatus)) {
            throw new ApiException("Sale is already voided.", HttpStatus.CONFLICT);
        }

        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT product_id, quantity FROM sale_items WHERE sale_id = ?", id);
        for (Map<String, Object> item : items) {
            Number productId = (Number) item.get("product_id");
            Number quantity = (Number) item.get("quantity");
            if (productId != null && quantity != null) {
                jdbc.update(
                        "UPDATE products SET stock_quantity = stock_quantity + ?, version = version + 1 "
                                + "WHERE id = ? AND business_id = ?",
                        quantity.doubleValue(), productId.longValue(), businessId);
            }
        }
        jdbc.update("UPDATE sales SET status = 'voided' WHERE id = ? AND business_id = ?",
                id, businessId);
        return Map.of("id", id, "status", "voided");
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

    private Map<String, Object> requireOwnedSale(Long id, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM sales WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException("Sale not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> sale = rows.get(0);
        if (!businessId.equals(((Number) sale.get("business_id")).longValue())) {
            throw new ApiException("Access denied: sale does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        return sale;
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

    private Map<String, Object> requireOwnedProduct(Long productId, Long businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, business_id, stock_quantity, is_active FROM products WHERE id = ?", productId);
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

    private static Long resolveBusinessId(Long queryBusinessId, Long bodyBusinessId) {
        if (queryBusinessId != null && bodyBusinessId != null && !queryBusinessId.equals(bodyBusinessId)) {
            throw new ApiException("businessId mismatch between query parameter and request body.", HttpStatus.BAD_REQUEST);
        }
        Long resolved = bodyBusinessId != null ? bodyBusinessId : queryBusinessId;
        if (resolved == null || resolved <= 0) {
            throw new ApiException("A valid positive businessId is required.", HttpStatus.BAD_REQUEST);
        }
        return resolved;
    }

    private static String normalizePaymentMode(String rawMode, String fallback) {
        String value = rawMode == null || rawMode.isBlank() ? fallback : rawMode.trim();
        if (!ALLOWED_PAYMENT_MODES.contains(value.toLowerCase(Locale.ROOT))) {
            throw new ApiException("Invalid paymentMode. Allowed values: Cash, Card, UPI, Credit, Bank Transfer, Cheque, Split.",
                    HttpStatus.BAD_REQUEST);
        }
        return value;
    }

    private static String normalizeCreateStatus(String rawStatus, String fallback) {
        String value = rawStatus == null || rawStatus.isBlank() ? fallback : rawStatus.trim();
        if (!ALLOWED_CREATE_STATUSES.contains(value.toLowerCase(Locale.ROOT))) {
            throw new ApiException("Invalid sale status. Allowed values: completed, pending, partial, hold, draft, Payment Completed.",
                    HttpStatus.BAD_REQUEST);
        }
        return value;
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
