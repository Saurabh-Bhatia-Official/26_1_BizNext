package com.biznext.erp.transactions;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Validated
@RequestMapping("/api/purchases")
public class PurchaseController {
    private final PurchaseService service;

    public PurchaseController(PurchaseService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam @Positive Long businessId) {
        return service.list(businessId);
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable @Positive Long id,
                                   @RequestParam @Positive Long businessId) {
        return service.get(id, businessId);
    }

    @PostMapping
    public Map<String, Object> create(@Valid @RequestBody PurchaseRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}/payment")
    public Map<String, Object> addPayment(@PathVariable @Positive Long id,
                                          @RequestParam @Positive Long businessId,
                                          @Valid @RequestBody PaymentRequest request) {
        return service.addPayment(id, businessId, request);
    }

    @GetMapping("/last-price")
    public Map<String, Object> lastPrice(@RequestParam @Positive Long supplierId,
                                         @RequestParam @Positive Long productId,
                                         @RequestParam @Positive Long businessId) {
        return service.lastPrice(supplierId, productId, businessId);
    }
}
