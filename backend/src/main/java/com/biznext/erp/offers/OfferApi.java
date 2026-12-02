package com.biznext.erp.offers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

record OfferRequest(
        @NotNull(message = "businessId is required.") @Positive(message = "businessId must be positive.") Long businessId,
        @NotBlank(message = "Offer name is required.") @Size(max = 255) String name,
        @NotBlank(message = "offerType is required.") @Size(max = 64) String offerType,
        @NotBlank(message = "discountType is required.") @Size(max = 32) String discountType,
        @DecimalMin(value = "0.0", message = "discountValue must not be negative.") Double discountValue,
        @DecimalMin(value = "0.0", message = "minQty must not be negative.") Double minQty,
        @DecimalMin(value = "0.0", message = "minAmount must not be negative.") Double minAmount,
        @Size(max = 32) String applyTo,
        @Positive(message = "targetId must be positive.") Long targetId,
        @DecimalMin(value = "0.0", message = "buyQty must not be negative.") Double buyQty,
        @DecimalMin(value = "0.0", message = "getQty must not be negative.") Double getQty,
        LocalDateTime startDate,
        LocalDateTime endDate,
        Boolean active,
        @Size(max = 2000) String posterUrl,
        @Size(max = 255) String posterPublicId
) {}

@RestController
@Validated
@RequestMapping("/api/offers")
class OfferController {
    private final OfferService service;

    OfferController(OfferService service) {
        this.service = service;
    }

    @GetMapping
    List<OfferEntity> list(@RequestParam @Positive Long businessId) {
        return service.list(businessId);
    }

    @PostMapping
    ResponseEntity<OfferEntity> create(@Valid @RequestBody OfferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{id}")
    OfferEntity update(@PathVariable @Positive Long id,
                       @RequestParam @Positive Long businessId,
                       @Valid @RequestBody OfferRequest request) {
        return service.update(id, businessId, request);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable @Positive Long id,
                                @RequestParam(required = false) @Positive Long businessId) {
        service.delete(id, businessId);
        return ResponseEntity.noContent().build();
    }
}
