package com.biznext.erp.settings;

import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@Validated
@RequestMapping("/api/settings")
public class SettingsController {
    private final SettingsService service;

    public SettingsController(SettingsService service) {
        this.service = service;
    }

    @GetMapping
    public Map<String, String> get(@RequestParam @Positive Long businessId) {
        return service.get(businessId);
    }

    @PutMapping
    public Map<String, String> update(@RequestParam @Positive Long businessId,
                                      @RequestBody Map<String, String> settings) {
        return service.update(businessId, settings);
    }
}
