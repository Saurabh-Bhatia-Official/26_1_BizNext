package com.biznext.erp.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/inventory")
public class InventoryMovementController {
    private final InventoryMovementService service;

    public InventoryMovementController(InventoryMovementService service) {
        this.service = service;
    }

    @GetMapping("/movements")
    public List<InventoryMovementResponse> getMovements(
            @RequestParam @Positive Long businessId,
            @RequestParam(required = false) @Positive Long productId,
            @RequestParam(required = false) @Positive Long warehouseId,
            @RequestParam(required = false) InventoryMovementType type,
            @RequestParam(required = false) String search
    ) {
        return service.getMovements(businessId, productId, warehouseId, type, search);
    }

    @GetMapping("/movements/page")
    public List<InventoryMovementResponse> getMovementsPage(
            @RequestParam @Positive Long businessId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return service.getMovementsPage(businessId, pageable).getContent();
    }

    @GetMapping("/movements/product/{productId}")
    public List<InventoryMovementResponse> getProductHistory(@PathVariable @Positive Long productId,
                                                           @RequestParam @Positive Long businessId) {
        return service.getProductMovementHistory(businessId, productId);
    }

    @GetMapping("/movements/warehouse/{warehouseId}")
    public List<InventoryMovementResponse> getWarehouseHistory(@PathVariable @Positive Long warehouseId,
                                                             @RequestParam @Positive Long businessId) {
        return service.getWarehouseMovementHistory(businessId, warehouseId);
    }

    @GetMapping("/stock")
    public Double getAvailableStock(@RequestParam @Positive Long businessId,
                                   @RequestParam @Positive Long productId,
                                   @RequestParam @Positive Long warehouseId) {
        return service.getAvailableStock(businessId, productId, warehouseId);
    }

    @PostMapping("/movements")
    public ResponseEntity<InventoryMovementResponse> createMovement(@Valid @RequestBody InventoryMovementRequest request) {
        return ResponseEntity.ok(service.createMovement(request));
    }
}
