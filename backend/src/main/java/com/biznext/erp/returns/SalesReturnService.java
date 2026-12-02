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
public class SalesReturnService {
    private final SalesReturnRepository repository;
    private final InventoryMovementService inventoryMovementService;
    private final JdbcTemplate jdbc;

    public SalesReturnService(SalesReturnRepository repository, InventoryMovementService inventoryMovementService) {
        this(repository, inventoryMovementService, null);
    }

    @Autowired
    public SalesReturnService(SalesReturnRepository repository,
                              InventoryMovementService inventoryMovementService,
                              JdbcTemplate jdbc) {
        this.repository = repository;
        this.inventoryMovementService = inventoryMovementService;
        this.jdbc = jdbc;
    }

    public List<SalesReturnResponse> getByBusiness(Long businessId) {
        return repository.findByBusinessIdOrderByCreatedAtDesc(businessId)
                .stream().map(SalesReturnResponse::fromEntity).toList();
    }

    @Transactional
    public SalesReturnResponse createReturn(SalesReturnRequest request) {
        validate(request);
        verifyReferences(request);

        SalesReturnEntity entity = new SalesReturnEntity();
        entity.setBusinessId(request.businessId());
        entity.setSalesInvoiceId(request.salesInvoiceId());
        entity.setCustomerId(request.customerId());
        entity.setReason(request.reason());
        entity.setReferenceAccountId(request.referenceAccountId());
        entity.setCreatedBy(request.createdBy());
        entity.setStatus(ReturnStatus.PENDING);

        List<SalesReturnItemEntity> items = new ArrayList<>();
        double total = 0.0;
        for (ReturnItemRequest item : request.items()) {
            if (item.quantity() == null || item.quantity() <= 0) {
                throw new ApiException("Return quantity must be greater than zero.", HttpStatus.BAD_REQUEST);
            }
            if (item.unitPrice() == null || item.unitPrice() <= 0) {
                throw new ApiException("Return unit price must be greater than zero.", HttpStatus.BAD_REQUEST);
            }
            if (item.quantity() > (item.originalQuantity() == null ? item.quantity() : item.originalQuantity())) {
                throw new ApiException("Return quantity cannot exceed the original invoice quantity.", HttpStatus.BAD_REQUEST);
            }
            SalesReturnItemEntity line = new SalesReturnItemEntity(entity, item.productId(), item.quantity(), item.unitPrice(), item.reason());
            total += line.getTotalAmount();
            items.add(line);
        }
        entity.setTotalAmount(total);
        entity.setRefundAmount(total);
        entity.setItems(items);
        for (SalesReturnItemEntity item : items) {
            item.setSalesReturn(entity);
        }
        return SalesReturnResponse.fromEntity(repository.save(entity));
    }

    @Transactional
    public SalesReturnResponse approveReturn(Long id) {
        return approveReturn(id, null);
    }

    @Transactional
    public SalesReturnResponse approveReturn(Long id, Long businessId) {
        SalesReturnEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Sales return not found.", HttpStatus.NOT_FOUND));
        if (businessId != null && !businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: sales return does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        if (entity.getStatus() != ReturnStatus.PENDING && entity.getStatus() != ReturnStatus.DRAFT) {
            throw new ApiException("Sales return has already been processed.", HttpStatus.CONFLICT);
        }
        entity.setStatus(ReturnStatus.APPROVED);
        entity.setApprovedAt(LocalDateTime.now());
        for (SalesReturnItemEntity item : entity.getItems()) {
            inventoryMovementService.createMovement(new InventoryMovementRequest(
                    entity.getBusinessId(),
                    item.getProductId(),
                    1L,
                    InventoryMovementType.RETURN_IN,
                    item.getQuantity(),
                    item.getUnitPrice(),
                    "SALES_RETURN",
                    entity.getId(),
                    "system",
                    "Approved sales return"
            ));
        }
        return SalesReturnResponse.fromEntity(repository.save(entity));
    }

    @Transactional
    public SalesReturnResponse rejectReturn(Long id, String reason) {
        return rejectReturn(id, null, reason);
    }

    @Transactional
    public SalesReturnResponse rejectReturn(Long id, Long businessId, String reason) {
        SalesReturnEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Sales return not found.", HttpStatus.NOT_FOUND));
        if (businessId != null && !businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: sales return does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        if (entity.getStatus() != ReturnStatus.PENDING && entity.getStatus() != ReturnStatus.DRAFT) {
            throw new ApiException("Sales return has already been processed.", HttpStatus.CONFLICT);
        }
        entity.setStatus(ReturnStatus.REJECTED);
        entity.setRejectedAt(LocalDateTime.now());
        entity.setReason(reason == null ? entity.getReason() : reason);
        return SalesReturnResponse.fromEntity(repository.save(entity));
    }

    private void verifyReferences(SalesReturnRequest request) {
        if (jdbc == null) {
            return;
        }
        Long businessId = request.businessId();
        Map<String, Object> sale = requireOwnedRecord("sales", request.salesInvoiceId(), businessId, "Sales invoice");
        String saleStatus = String.valueOf(sale.get("status"));
        if ("voided".equalsIgnoreCase(saleStatus) || "cancelled".equalsIgnoreCase(saleStatus)) {
            throw new ApiException("Cannot return items for a voided or cancelled sale.", HttpStatus.BAD_REQUEST);
        }
        Object invoiceCustomer = sale.get("customer_id");
        if (invoiceCustomer instanceof Number num && num.longValue() != request.customerId()) {
            throw new ApiException("Customer does not match the referenced sales invoice.", HttpStatus.BAD_REQUEST);
        }
        requireOwnedRecord("customers", request.customerId(), businessId, "Customer");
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

    private void validate(SalesReturnRequest request) {
        if (request.businessId() == null || request.businessId() <= 0) {
            throw new ApiException("A valid business ID is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.salesInvoiceId() == null || request.salesInvoiceId() <= 0) {
            throw new ApiException("A valid sales invoice ID is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.customerId() == null || request.customerId() <= 0) {
            throw new ApiException("A valid customer ID is required.", HttpStatus.BAD_REQUEST);
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException("At least one return item is required.", HttpStatus.BAD_REQUEST);
        }
    }
}
