package com.biznext.erp.returns;

import com.biznext.erp.ApiException;
import com.biznext.erp.inventory.InventoryMovementRequest;
import com.biznext.erp.inventory.InventoryMovementService;
import com.biznext.erp.inventory.InventoryMovementType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PurchaseReturnService {
    private final PurchaseReturnRepository repository;
    private final InventoryMovementService inventoryMovementService;
    private final JdbcTemplate jdbc;

    public PurchaseReturnService(PurchaseReturnRepository repository, InventoryMovementService inventoryMovementService) {
        this(repository, inventoryMovementService, null);
    }

    @Autowired
    public PurchaseReturnService(PurchaseReturnRepository repository,
                                 InventoryMovementService inventoryMovementService,
                                 JdbcTemplate jdbc) {
        this.repository = repository;
        this.inventoryMovementService = inventoryMovementService;
        this.jdbc = jdbc;
    }

    public List<PurchaseReturnResponse> getByBusiness(Long businessId) {
        return repository.findByBusinessIdOrderByCreatedAtDesc(businessId)
                .stream().map(PurchaseReturnResponse::fromEntity).toList();
    }

    @Transactional
    public PurchaseReturnResponse createReturn(PurchaseReturnRequest request) {
        validate(request);
        verifyReferences(request);

        PurchaseReturnEntity entity = new PurchaseReturnEntity();
        entity.setBusinessId(request.businessId());
        entity.setPurchaseInvoiceId(request.purchaseInvoiceId());
        entity.setSupplierId(request.supplierId());
        entity.setReason(request.reason());
        entity.setReferenceAccountId(request.referenceAccountId());
        entity.setCreatedBy(request.createdBy());
        entity.setStatus(ReturnStatus.PENDING);

        List<PurchaseReturnItemEntity> items = new ArrayList<>();
        double total = 0.0;
        for (ReturnItemRequest item : request.items()) {
            if (item.quantity() == null || item.quantity() <= 0) {
                throw new ApiException("Return quantity must be greater than zero.", HttpStatus.BAD_REQUEST);
            }
            if (item.unitPrice() == null || item.unitPrice() <= 0) {
                throw new ApiException("Return unit price must be greater than zero.", HttpStatus.BAD_REQUEST);
            }
            if (item.quantity() > (item.originalQuantity() == null ? item.quantity() : item.originalQuantity())) {
                throw new ApiException("Return quantity cannot exceed the original purchase quantity.", HttpStatus.BAD_REQUEST);
            }
            PurchaseReturnItemEntity line = new PurchaseReturnItemEntity(entity, item.productId(), item.quantity(), item.unitPrice(), item.reason());
            total += line.getTotalAmount();
            items.add(line);
        }
        entity.setTotalAmount(total);
        entity.setCreditAmount(total);
        entity.setItems(items);
        for (PurchaseReturnItemEntity item : items) {
            item.setPurchaseReturn(entity);
        }
        return PurchaseReturnResponse.fromEntity(repository.save(entity));
    }

    @Transactional
    public PurchaseReturnResponse approveReturn(Long id) {
        return approveReturn(id, null);
    }

    @Transactional
    public PurchaseReturnResponse approveReturn(Long id, Long businessId) {
        PurchaseReturnEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Purchase return not found.", HttpStatus.NOT_FOUND));
        if (businessId != null && !businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: purchase return does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        if (entity.getStatus() != ReturnStatus.PENDING && entity.getStatus() != ReturnStatus.DRAFT) {
            throw new ApiException("Purchase return has already been processed.", HttpStatus.CONFLICT);
        }
        entity.setStatus(ReturnStatus.APPROVED);
        entity.setApprovedAt(LocalDateTime.now());
        for (PurchaseReturnItemEntity item : entity.getItems()) {
            inventoryMovementService.createMovement(new InventoryMovementRequest(
                    entity.getBusinessId(),
                    item.getProductId(),
                    1L,
                    InventoryMovementType.RETURN_OUT,
                    item.getQuantity(),
                    item.getUnitPrice(),
                    "PURCHASE_RETURN",
                    entity.getId(),
                    "system",
                    "Approved purchase return"
            ));
        }
        return PurchaseReturnResponse.fromEntity(repository.save(entity));
    }

    @Transactional
    public PurchaseReturnResponse rejectReturn(Long id, String reason) {
        return rejectReturn(id, null, reason);
    }

    @Transactional
    public PurchaseReturnResponse rejectReturn(Long id, Long businessId, String reason) {
        PurchaseReturnEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Purchase return not found.", HttpStatus.NOT_FOUND));
        if (businessId != null && !businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: purchase return does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        if (entity.getStatus() != ReturnStatus.PENDING && entity.getStatus() != ReturnStatus.DRAFT) {
            throw new ApiException("Purchase return has already been processed.", HttpStatus.CONFLICT);
        }
        entity.setStatus(ReturnStatus.REJECTED);
        entity.setRejectedAt(LocalDateTime.now());
        entity.setReason(reason == null ? entity.getReason() : reason);
        return PurchaseReturnResponse.fromEntity(repository.save(entity));
    }

    private void verifyReferences(PurchaseReturnRequest request) {
        if (jdbc == null) {
            return;
        }
        Long businessId = request.businessId();
        Map<String, Object> purchase = requireOwnedRecord("purchases", request.purchaseInvoiceId(), businessId, "Purchase invoice");
        if ("cancelled".equalsIgnoreCase(String.valueOf(purchase.get("status")))) {
            throw new ApiException("Cannot return items for a cancelled purchase.", HttpStatus.BAD_REQUEST);
        }
        Object invoiceSupplier = purchase.get("supplier_id");
        if (invoiceSupplier instanceof Number num && num.longValue() != request.supplierId()) {
            throw new ApiException("Supplier does not match the referenced purchase invoice.", HttpStatus.BAD_REQUEST);
        }
        requireOwnedRecord("suppliers", request.supplierId(), businessId, "Supplier");
        if (request.referenceAccountId() != null) {
            requireOwnedRecord("chart_of_accounts", request.referenceAccountId(), businessId, "Account");
        }
        for (ReturnItemRequest item : request.items()) {
            requireOwnedRecord("products", item.productId(), businessId, "Product " + item.productId());
        }
    }

    private Map<String, Object> requireOwnedRecord(String table, Long id, Long businessId, String label) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM " + table + " WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(label + " not found.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> row = rows.get(0);
        if (!businessId.equals(((Number) row.get("business_id")).longValue())) {
            throw new ApiException("Access denied: " + label + " does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        return row;
    }

    private void validate(PurchaseReturnRequest request) {
        if (request.businessId() == null || request.businessId() <= 0) {
            throw new ApiException("A valid business ID is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.purchaseInvoiceId() == null || request.purchaseInvoiceId() <= 0) {
            throw new ApiException("A valid purchase invoice ID is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.supplierId() == null || request.supplierId() <= 0) {
            throw new ApiException("A valid supplier ID is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException("At least one return item is required.", HttpStatus.BAD_REQUEST);
        }
    }
}
