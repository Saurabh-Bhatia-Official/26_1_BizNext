package com.biznext.erp.transactions;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@Validated
@RequestMapping("/api/sales")
public class SalesController {
    private final SalesService service;

    public SalesController(SalesService service) {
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
    public Map<String, Object> create(@Valid @RequestBody SaleRequest request) {
        return service.create(request);
    }

    @GetMapping("/next-invoice")
    public Map<String, Object> nextInvoice(@RequestParam @Positive Long businessId) {
        return service.nextInvoice(businessId);
    }

    @PutMapping("/{id}/payment")
    public Map<String, Object> addPayment(@PathVariable @Positive Long id,
                                          @RequestParam(required = false) @Positive Long businessId,
                                          @Valid @RequestBody PaymentRequest request) {
        return service.addPayment(id, businessId, request);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> voidSale(@PathVariable @Positive Long id,
                                        @RequestParam @Positive Long businessId) {
        return service.voidSale(id, businessId);
    }
}
