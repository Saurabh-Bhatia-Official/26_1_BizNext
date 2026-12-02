package com.biznext.erp.returns;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/sales")
public class SalesReturnController {
    private final SalesReturnService service;

    public SalesReturnController(SalesReturnService service) {
        this.service = service;
    }

    @GetMapping("/returns")
    public List<SalesReturnResponse> getAll(@RequestParam @Positive Long businessId) {
        return service.getByBusiness(businessId);
    }

    @PostMapping("/returns")
    public ResponseEntity<SalesReturnResponse> createReturn(@Valid @RequestBody SalesReturnRequest request) {
        return ResponseEntity.ok(service.createReturn(request));
    }

    @PostMapping("/returns/{id}/approve")
    public ResponseEntity<SalesReturnResponse> approve(@PathVariable @Positive Long id,
                                                       @RequestParam(required = false) @Positive Long businessId) {
        return ResponseEntity.ok(service.approveReturn(id, businessId));
    }

    @PostMapping("/returns/{id}/reject")
    public ResponseEntity<SalesReturnResponse> reject(@PathVariable @Positive Long id,
                                                      @RequestParam(required = false) @Positive Long businessId,
                                                      @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(service.rejectReturn(id, businessId, reason));
    }
}
