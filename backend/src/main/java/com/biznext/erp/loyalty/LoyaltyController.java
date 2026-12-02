package com.biznext.erp.loyalty;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/loyalty")
public class LoyaltyController {
    private final LoyaltyService service;

    public LoyaltyController(LoyaltyService service) {
        this.service = service;
    }

    @PostMapping("/adjust")
    public Map<String, Object> adjust(@Valid @RequestBody LoyaltyAdjustRequest request) {
        return service.adjust(request);
    }

    @PostMapping("/reset")
    public Map<String, Object> reset(@Valid @RequestBody LoyaltyResetRequest request) {
        return service.reset(request);
    }
}
